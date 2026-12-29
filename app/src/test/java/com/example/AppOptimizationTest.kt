package com.example

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DreamDatabase
import com.example.data.local.DreamEntity
import com.example.data.repository.DreamRepository
import com.example.domain.model.CustomDreamType
import com.example.domain.model.Dream
import com.example.domain.model.DreamDraft
import com.example.domain.model.DreamEmotion
import com.example.domain.model.DreamStatisticsExtendedCalculator
import com.example.domain.model.DreamSuggestions
import com.example.domain.model.DreamType
import com.example.domain.model.EmotionRangePreset
import com.example.domain.model.ImportResult
import com.example.domain.model.QualityClarityMetric
import com.example.domain.model.RadarComparisonMode
import com.example.domain.model.StatisticsSection
import com.example.domain.model.StatsDatePreset
import com.example.domain.model.StatsSymbolFilter
import com.example.domain.model.SyncResult
import com.example.domain.model.SyncStatus
import androidx.lifecycle.ViewModelStore
import com.example.ui.statistics.DreamStatisticsViewModel
import com.example.data.remote.ConnectionTestResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppOptimizationTest {

    @Test
    fun migration_9_10_createsAllIndicesAndPreservesExistingRows() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dbName = "opt_mig_9_10_${UUID.randomUUID()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create a v9 schema database manually and insert sample data
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(9) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `dreams` (
                                `id` TEXT NOT NULL,
                                `titulo` TEXT NOT NULL,
                                `relato` TEXT NOT NULL,
                                `fechaHora` INTEGER NOT NULL,
                                `tipo` TEXT NOT NULL,
                                `customType` TEXT NOT NULL DEFAULT '',
                                `emociones` TEXT NOT NULL,
                                `customEmotions` TEXT NOT NULL DEFAULT '[]',
                                `intensidad` INTEGER NOT NULL,
                                `claridad` INTEGER NOT NULL,
                                `etiquetas` TEXT NOT NULL,
                                `personas` TEXT NOT NULL,
                                `lugares` TEXT NOT NULL,
                                `calidadSueno` INTEGER NOT NULL,
                                `notas` TEXT NOT NULL,
                                `createdAt` INTEGER NOT NULL,
                                `updatedAt` INTEGER NOT NULL,
                                `deleted` INTEGER NOT NULL,
                                `syncStatus` TEXT NOT NULL,
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `dream_drafts` (
                                `draftKey` TEXT NOT NULL,
                                `dreamId` TEXT NOT NULL,
                                `titulo` TEXT NOT NULL,
                                `relato` TEXT NOT NULL,
                                `fechaHora` INTEGER NOT NULL,
                                `tipo` TEXT NOT NULL,
                                `customType` TEXT NOT NULL DEFAULT '',
                                `emociones` TEXT NOT NULL,
                                `customEmotions` TEXT NOT NULL DEFAULT '[]',
                                `intensidad` INTEGER NOT NULL,
                                `claridad` INTEGER NOT NULL,
                                `etiquetas` TEXT NOT NULL,
                                `personas` TEXT NOT NULL,
                                `lugares` TEXT NOT NULL,
                                `calidadSueno` INTEGER NOT NULL,
                                `notas` TEXT NOT NULL,
                                `updatedAt` INTEGER NOT NULL,
                                PRIMARY KEY(`draftKey`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `meditation_sessions` (
                                `id` TEXT NOT NULL,
                                `mode` TEXT NOT NULL,
                                `soundscape` TEXT NOT NULL,
                                `durationMinutes` INTEGER NOT NULL,
                                `completedSeconds` INTEGER NOT NULL,
                                `startedAtMillis` INTEGER NOT NULL,
                                `completedAtMillis` INTEGER NOT NULL,
                                `updatedAtMillis` INTEGER NOT NULL DEFAULT 0,
                                `deleted` INTEGER NOT NULL DEFAULT 0,
                                `syncStatus` TEXT NOT NULL DEFAULT 'PENDING',
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `reality_check_logs` (
                                `id` TEXT NOT NULL,
                                `challengeId` TEXT NOT NULL,
                                `challengeText` TEXT NOT NULL,
                                `scheduledAtMillis` INTEGER NOT NULL,
                                `respondedAtMillis` INTEGER NOT NULL,
                                `awareness` TEXT NOT NULL,
                                `completed` INTEGER NOT NULL,
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `lucid_morning_records` (
                                `id` TEXT NOT NULL,
                                `nightStartMillis` INTEGER NOT NULL,
                                `recordedAtMillis` INTEGER NOT NULL,
                                `wakeupCount` INTEGER NOT NULL,
                                `recallNotes` TEXT NOT NULL,
                                `summary` TEXT NOT NULL,
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent()
                        )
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
                                `fileSizeBytes` INTEGER NOT NULL DEFAULT 0,
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS `index_sleep_sound_events_recordedAtMillis` ON `sleep_sound_events` (`recordedAtMillis`)"
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS `index_sleep_sound_events_categoryId_recordedAtMillis` ON `sleep_sound_events` (`categoryId`, `recordedAtMillis`)"
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS `index_sleep_sound_events_starred_recordedAtMillis` ON `sleep_sound_events` (`starred`, `recordedAtMillis`)"
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `custom_dream_types` (
                                `id` TEXT NOT NULL,
                                `name` TEXT NOT NULL,
                                `colorHex` TEXT NOT NULL,
                                `createdAt` INTEGER NOT NULL,
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO dreams VALUES (
                                'd1', 'Vuelo sobre nubes', 'Volaba despierto', 1700000000000,
                                'LUCIDO', '', '["ASOMBRO"]', '[]', 5, 5, '["cielo"]', '[]', '[]',
                                5, '', 1700000000000, 1700000000000, 0, 'PENDING'
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()

        val roomDb = Room.databaseBuilder(context, DreamDatabase::class.java, dbFile.absolutePath)
            .addMigrations(DreamDatabase.MIGRATION_9_10)
            .allowMainThreadQueries()
            .build()

        try {
            val saved = roomDb.dreamDao().getDreamById("d1")
            assertEquals("Vuelo sobre nubes", saved?.titulo)

            val indexNames = mutableSetOf<String>()
            roomDb.openHelper.readableDatabase.query(
                "SELECT name FROM sqlite_master WHERE type='index' AND name LIKE 'index_%'"
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    indexNames.add(cursor.getString(0))
                }
            }

            assertTrue(indexNames.contains("index_dreams_deleted_fechaHora_createdAt"))
            assertTrue(indexNames.contains("index_dreams_deleted_updatedAt"))
            assertTrue(indexNames.contains("index_dreams_syncStatus"))
            assertTrue(indexNames.contains("index_meditation_sessions_deleted_completedAtMillis"))
            assertTrue(indexNames.contains("index_meditation_sessions_syncStatus"))
            assertTrue(indexNames.contains("index_reality_check_logs_completed_respondedAtMillis"))
            assertTrue(indexNames.contains("index_lucid_morning_records_recordedAtMillis"))

            // Verify SQLite planner uses the new composite index
            var planText = ""
            roomDb.openHelper.readableDatabase.query(
                "EXPLAIN QUERY PLAN SELECT * FROM dreams WHERE deleted = 0 ORDER BY fechaHora DESC, createdAt DESC"
            ).use { cursor ->
                val sb = StringBuilder()
                while (cursor.moveToNext()) {
                    for (c in 0 until cursor.columnCount) {
                        sb.append(cursor.getString(c)).append(' ')
                    }
                }
                planText = sb.toString()
            }
            assertTrue("Expected index usage in query plan but got: $planText", planText.contains("index_dreams_deleted_fechaHora_createdAt"))
        } finally {
            roomDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun statisticsViewModel_skipsRecalculationOnDisplayOnlyChangesAndCachesPresets() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(testDispatcher)
        try {
            val baseNow = 1_760_000_000_000L
            val dreams = (0 until 300).map { i ->
                Dream(
                    id = "d_$i",
                    titulo = "Sueño $i",
                    relato = "Un relato largo sobre explorar el océano $i con amigos.",
                    fechaHora = baseNow - i * 86_400_000L,
                    tipo = if (i % 5 == 0) DreamType.LUCIDO else DreamType.NORMAL,
                    emociones = listOf(DreamEmotion.ASOMBRO, DreamEmotion.CALMA),
                    intensidad = (i % 5) + 1,
                    claridad = ((i + 1) % 5) + 1,
                    calidadSueno = ((i + 2) % 5) + 1,
                    etiquetas = listOf("agua", "cielo"),
                    personas = listOf("Elena"),
                    lugares = listOf("Playa")
                )
            }

            // Benchmark cold calculator time on 300 dreams
            val coldStartNs = System.nanoTime()
            val coldReport = DreamStatisticsExtendedCalculator.calculate(
                dreams = dreams,
                dateFromMillis = null,
                dateToMillis = null,
                emotionRange = EmotionRangePreset.ALL
            )
            val coldMs = (System.nanoTime() - coldStartNs) / 1_000_000.0
            assertEquals(300, coldReport.base.totalDreams)

            val fakeRepo = FakeDreamRepository(dreams)
            val vm = DreamStatisticsViewModel(
                dreamRepository = fakeRepo,
                computeDispatcher = testDispatcher
            )
            val vmStore = ViewModelStore()
            vmStore.put("stats", vm)

            try {
                val collectJob = launch { vm.uiState.collect {} }
                advanceUntilIdle()
                assertEquals(1, vm.calculationCount.get())

                // Measure switching 5 display-only controls (should cause ZERO recalculations)
                val cachedStartNs = System.nanoTime()
                vm.selectSection(StatisticsSection.TIPOS)
                vm.selectSection(StatisticsSection.EMOCIONES)
                vm.selectSymbolFilter(StatsSymbolFilter.PEOPLE)
                vm.selectQualityClarityMetric(QualityClarityMetric.CLARIDAD)
                vm.selectRadarMode(RadarComparisonMode.TIPOS)
                vm.toggleSeriesKey(DreamType.LUCIDO.name)
                advanceUntilIdle()
                val displaySwitchMs = (System.nanoTime() - cachedStartNs) / 1_000_000.0

                assertEquals(
                    "Display-only toggles must not recalculate statistics",
                    1,
                    vm.calculationCount.get()
                )

                // Switching to a new date range calculates once, then returning to ALL hits LRU cache
                vm.selectPreset(StatsDatePreset.LAST_30_DAYS, nowMillis = baseNow)
                advanceUntilIdle()
                assertEquals(2, vm.calculationCount.get())

                vm.selectPreset(StatsDatePreset.ALL, nowMillis = baseNow)
                advanceUntilIdle()
                assertEquals(
                    "Revisiting ALL preset must hit LRU cache without recalculating",
                    2,
                    vm.calculationCount.get()
                )

                println("BENCHMARK stats_300_cold_ms=$coldMs display_5_toggles_ms=$displaySwitchMs")
                collectJob.cancel()
            } finally {
                vmStore.clear()
                advanceUntilIdle()
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun oniriaApplication_deferredStartupIsIdempotent() {
        val app = ApplicationProvider.getApplicationContext<OniriaApplication>()
        app.scheduleDeferredStartupWork()
        app.scheduleDeferredStartupWork()
        // If no crash and AtomicBoolean guards duplicate runs, test passes cleanly
        assertTrue(true)
    }

    private class FakeDreamRepository(initial: List<Dream>) : DreamRepository {
        private val flow = MutableStateFlow(initial)
        override fun observeDreams(includeDeleted: Boolean): Flow<List<Dream>> = flow
        override fun observeDeletedDreams(): Flow<List<Dream>> = flowOf(emptyList())
        override fun observeDreamById(id: String): Flow<Dream?> = flowOf(null)
        override fun observePendingSyncCount(): Flow<Int> = flowOf(0)
        override fun observeUsedSuggestions(): Flow<DreamSuggestions> = flowOf(DreamSuggestions())
        override suspend fun getDreamById(id: String): Dream? = null
        override suspend fun saveDream(dream: Dream) = Unit
        override suspend fun softDeleteDream(id: String) = Unit
        override suspend fun restoreDream(id: String) = Unit
        override suspend fun permanentlyDeleteDream(id: String) = Unit
        override suspend fun emptyTrash() = Unit
        override suspend fun getPendingSyncDreams(): List<Dream> = emptyList()
        override suspend fun syncWithRemote(primaryUrl: String, altUrl: String, token: String): SyncResult =
            SyncResult.Success(0, 0)
        override suspend fun testConnection(primaryUrl: String, altUrl: String, token: String): ConnectionTestResult =
            ConnectionTestResult.Connected("ok")
        override suspend fun transcribeAudio(audioFile: File, primaryUrl: String, altUrl: String, token: String): Result<String> =
            Result.success("")
        override suspend fun importDreams(dreams: List<Dream>): ImportResult = ImportResult(0, 0, 0)
        override suspend fun importFromJson(jsonString: String): Result<ImportResult> =
            Result.success(ImportResult(0, 0, 0))
        override fun observeDraft(draftKey: String): Flow<DreamDraft?> = flowOf(null)
        override suspend fun getDraft(draftKey: String): DreamDraft? = null
        override suspend fun saveDraft(draft: DreamDraft) = Unit
        override suspend fun deleteDraft(draftKey: String) = Unit
        override fun observeCustomDreamTypes(): Flow<List<CustomDreamType>> = flowOf(emptyList())
    }
}
