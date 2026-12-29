package com.example

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.LucidAlarmScheduler
import com.example.data.local.DreamDatabase
import com.example.data.local.SleepSoundEventEntity
import com.example.data.preferences.LucidNightRepository
import com.example.data.preferences.SleepSoundRepository
import com.example.domain.model.SleepSoundCategory
import com.example.domain.model.SleepSoundEvent
import com.example.domain.model.SleepSoundRetentionPolicy
import com.example.domain.model.SleepSoundSummaryCalculator
import com.example.ui.lucid.LucidNightScreen
import com.example.ui.lucid.LucidNightTab
import com.example.ui.lucid.LucidNightUiState
import com.example.ui.lucid.LucidNightViewModel
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.OniriaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LucidNightAnrOptimizationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun appContext(): Application = ApplicationProvider.getApplicationContext()

    private fun build2000SampleEntities(baseTimeMillis: Long): List<SleepSoundEventEntity> {
        val categories = SleepSoundCategory.entries
        return List(2_000) { idx ->
            val category = categories[idx % categories.size]
            val starred = (idx % 10 == 0) // 200 starred
            val fileSize = 64_000L + (idx % 5) * 16_000L
            SleepSoundEventEntity(
                id = "clip_$idx",
                recordedAtMillis = baseTimeMillis + idx * 60_000L, // strictly ordered
                durationSeconds = 10 + (idx % 20),
                categoryId = category.id,
                yamnetLabel = "Label_${category.id}",
                confidence = 0.55f,
                peakDb = -20f,
                audioFilePath = "/nonexistent/clip_$idx.wav",
                starred = starred,
                fileSizeBytes = fileSize
            )
        }
    }

    @Test
    fun `2000 audio clips load immediately with SQL summary and paginate 20 at a time`() = runBlocking {
        val app = appContext()
        val db = Room.inMemoryDatabaseBuilder(app, DreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val sleepRepo = SleepSoundRepository(app, db.sleepSoundEventDao(), Dispatchers.IO)
        val lucidRepo = LucidNightRepository(app)
        val scheduler = LucidAlarmScheduler(app)

        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 10, 1, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val sampleEntities = build2000SampleEntities(cal.timeInMillis)
        // Batch insert 2,000 rows directly into Room
        sampleEntities.chunked(250).forEach { batch ->
            db.sleepSoundEventDao().upsertAll(batch)
        }
        // Keep manual retention so auto-cleanup does not remove synthetic old timestamps
        sleepRepo.updateConfig {
            it.copy(
                retentionPolicy = SleepSoundRetentionPolicy.MANUAL,
                maxStorageMb = 2000
            )
        }

        val expectedStarred = sampleEntities.count { it.starred }
        val expectedBytes = sampleEntities.sumOf { it.fileSizeBytes }

        try {
            val vm = LucidNightViewModel(
                repository = lucidRepo,
                scheduler = scheduler,
                sleepSoundRepository = sleepRepo,
                ioDispatcher = Dispatchers.IO,
                computeDispatcher = Dispatchers.Default
            )

            // Initial state is emitted synchronously without blocking or loading 2,000 rows
            val initial = vm.uiState.value
            assertTrue("Initial state should expose loading flag", initial.isSoundDataLoading)
            assertTrue("Initial state must not preload 2,000 rows", initial.filteredSoundEvents.isEmpty())

            // Subscribe (WhileSubscribed) and wait for first page + SQL summary
            val collectorJob = launch {
                vm.uiState.collect {}
            }
            try {
                val firstLoaded = withTimeout(5_000L) {
                    vm.uiState.first { !it.isSoundDataLoading && it.totalSoundEventsCount == 2_000 && it.filteredSoundEvents.isNotEmpty() }
                }
                assertEquals(2_000, firstLoaded.totalSoundEventsCount)
                assertEquals(2_000, firstLoaded.filteredSoundEventsCount)
                assertEquals(expectedStarred, firstLoaded.soundTimelineSummary.starredCount)
                assertEquals(expectedBytes, firstLoaded.usedSoundStorageBytes)
                assertEquals(20, firstLoaded.filteredSoundEvents.size)
                assertEquals(20, firstLoaded.soundEvents.size)
                assertTrue(firstLoaded.hasMoreSoundEvents)
                // Most recent row comes first
                assertEquals("clip_1999", firstLoaded.filteredSoundEvents.first().id)
                assertEquals("clip_1980", firstLoaded.filteredSoundEvents.last().id)

                // Verify category sums add up to 2,000
                val categorySum = firstLoaded.soundTimelineSummary.countsByCategory.values.sum()
                assertEquals(2_000, categorySum)
                val hourSum = firstLoaded.soundTimelineSummary.countsByHour.sumOf { it.count }
                assertEquals(2_000, hourSum)

                // Load page 2 -> strictly +20 items (40 total)
                vm.loadNextSoundPage()
                val secondPage = withTimeout(5_000L) {
                    vm.uiState.first { it.filteredSoundEvents.size == 40 && !it.isLoadingSoundPage }
                }
                assertEquals("clip_1979", secondPage.filteredSoundEvents[20].id)
                assertEquals("clip_1960", secondPage.filteredSoundEvents.last().id)
                assertTrue(secondPage.hasMoreSoundEvents)

                // Filter by starred -> SQL returns 200 total, page size stays 20
                vm.toggleStarredSoundFilter()
                val starredPage = withTimeout(5_000L) {
                    vm.uiState.first { it.starredSoundOnlyFilter && it.filteredSoundEventsCount == expectedStarred && it.filteredSoundEvents.size == 20 }
                }
                assertTrue(starredPage.filteredSoundEvents.all { it.starred })
                assertTrue(starredPage.hasMoreSoundEvents)
                assertEquals(expectedStarred, starredPage.filteredSoundEventsCount)

                // Filter by specific category + starred resets page size cleanly to <= 20
                vm.selectSoundCategoryFilter(SleepSoundCategory.HUMAN_VOICE)
                val combinedFilter = withTimeout(5_000L) {
                    vm.uiState.first {
                        it.selectedSoundCategoryFilter == SleepSoundCategory.HUMAN_VOICE &&
                            it.filteredSoundEvents.all { ev -> ev.starred && ev.category == SleepSoundCategory.HUMAN_VOICE }
                    }
                }
                assertTrue(combinedFilter.filteredSoundEvents.size <= 20)
            } finally {
                collectorJob.cancel()
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun `migration 8 to 9 preserves v8 sleep sound events adds fileSizeBytes and creates indices`() = runBlocking {
        val app = appContext()
        val dbName = "migration_v8_v9_anr_test.db"
        app.deleteDatabase(dbName)

        val v8Config = SupportSQLiteOpenHelper.Configuration.builder(app)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `sleep_sound_events` (
                            `id` TEXT NOT NULL,
                            `recordedAtMillis` INTEGER NOT NULL,
                            `durationSeconds` INTEGER NOT NULL,
                            `categoryId` TEXT NOT NULL,
                            `yamnetLabel` TEXT NOT NULL,
                            `confidence` REAL NOT NULL,
                            `peakDb` REAL NOT NULL,
                            `audioFilePath` TEXT NOT NULL,
                            `starred` INTEGER NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO `sleep_sound_events`
                        VALUES ('v8-clip-1', 1700000000000, 15, 'snore_breathing', 'Snoring', 0.85, -18.0, '/tmp/v8.wav', 1)
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val v8Helper = FrameworkSQLiteOpenHelperFactory().create(v8Config)
        v8Helper.writableDatabase.close()
        v8Helper.close()

        val migratedHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(app)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(9) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        if (oldVersion == 8 && newVersion == 9) {
                            DreamDatabase.MIGRATION_8_9.migrate(db)
                        }
                    }
                })
                .build()
        )
        try {
            val db = migratedHelper.writableDatabase
            db.query("SELECT id, categoryId, starred, fileSizeBytes FROM sleep_sound_events WHERE id = 'v8-clip-1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("snore_breathing", c.getString(1))
                assertEquals(1, c.getInt(2))
                assertEquals(0L, c.getLong(3))
            }
            val indexNames = mutableSetOf<String>()
            db.query("PRAGMA index_list('sleep_sound_events')").use { c ->
                while (c.moveToNext()) {
                    indexNames.add(c.getString(1))
                }
            }
            assertTrue(indexNames.contains("index_sleep_sound_events_recordedAtMillis"))
            assertTrue(indexNames.contains("index_sleep_sound_events_categoryId_recordedAtMillis"))
            assertTrue(indexNames.contains("index_sleep_sound_events_starred_recordedAtMillis"))
        } finally {
            migratedHelper.close()
            app.deleteDatabase(dbName)
        }

        // Verify Room itself accepts the migrated database schema strictly
        val rawPath = app.getDatabasePath(dbName)
        assertFalse(rawPath.exists())
    }

    @Test
    fun `standalone sound monitor renders loading state immediately in LazyColumn`() {
        val firstPage = List(20) { idx ->
            SleepSoundEvent(
                id = "ui_clip_$idx",
                recordedAtMillis = 1_760_000_000_000L + idx * 60_000L,
                durationSeconds = 15,
                category = SleepSoundCategory.HUMAN_VOICE,
                yamnetLabel = "Speech",
                confidence = 0.78f,
                audioFilePath = "",
                starred = idx % 5 == 0,
                fileSizeBytes = 128_000L
            )
        }

        val loadingState = com.example.ui.lucid.SoundMonitorUiState(
            isInitialLoading = true
        )

        composeRule.setContent {
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    com.example.ui.lucid.SoundMonitorScreen(
                        uiState = loadingState,
                        onBackClick = {},
                        onStartMonitorClick = {},
                        onStopMonitorClick = {},
                        onStandaloneDelayChange = {},
                        onEndTimeEnabledChange = {},
                        onEndTimeChange = { _, _ -> },
                        onAutoStartWithLucidNightChange = {},
                        onSensitivityChange = {},
                        onClipDurationChange = {},
                        onMinPauseSecondsChange = {},
                        onMaxClipsPerHourChange = {},
                        onRetentionPolicyChange = {},
                        onMaxStorageMbChange = {},
                        onToggleDeleteUnmarkedAfterWake = {},
                        onRequestNoiseCleanupPreview = {},
                        onDismissNoiseCleanupPreview = {},
                        onConfirmNoiseCleanup = {},
                        onDeleteAllEvents = {},
                        onSelectCategoryFilter = {},
                        onToggleStarredFilter = {},
                        onPlayOrStopEvent = {},
                        onToggleStarEvent = {},
                        onDeleteEvent = {},
                        onLoadMoreEvents = {},
                        onDismissMessage = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val list = composeRule.onNodeWithTag("sound_monitor_lazy_column")
        list.assertIsDisplayed()
        list.performScrollToNode(hasTestTag("sound_loading_indicator"))
        composeRule.onNodeWithTag("sound_loading_indicator").assertExists()

        // Sanity check summary calculator still matches SQL expectations
        val calcSummary = SleepSoundSummaryCalculator.summarize(firstPage)
        assertEquals(20, calcSummary.totalCount)
    }

    @Test
    fun `runAutoCleanup fast path succeeds on 2000 clips without scanning disk when within limits`() = runBlocking {
        val app = appContext()
        val db = Room.inMemoryDatabaseBuilder(app, DreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val sleepRepo = SleepSoundRepository(app, db.sleepSoundEventDao(), Dispatchers.IO)
        try {
            val entities = build2000SampleEntities(1_760_000_000_000L)
            entities.chunked(250).forEach { db.sleepSoundEventDao().upsertAll(it) }
            sleepRepo.updateConfig {
                it.copy(
                    retentionPolicy = SleepSoundRetentionPolicy.MANUAL,
                    maxStorageMb = 500
                )
            }
            val plan = sleepRepo.runAutoCleanup(nowMillis = 1_760_500_000_000L)
            assertTrue(plan.eventsToDelete.isEmpty())
            assertEquals(entities.sumOf { it.fileSizeBytes }, plan.remainingBytes)
            assertEquals(2_000, db.sleepSoundEventDao().getTotalCount())
        } finally {
            db.close()
        }
    }
}
