package com.example

import android.app.Application
import android.content.Intent
import android.os.BatteryManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DreamDatabase
import com.example.data.local.OniriaFullBackupManager
import com.example.data.preferences.LucidNightRepository
import com.example.data.preferences.RealityCheckRepository
import com.example.data.preferences.SleepSoundRepository
import com.example.domain.model.DreamEmotion
import com.example.domain.model.DreamType
import com.example.domain.model.ImportResult
import com.example.domain.model.SleepMonitorRuntimeState
import com.example.domain.model.SleepMonitorSensitivity
import com.example.domain.model.SleepSoundCategory
import com.example.domain.model.SleepSoundEvent
import com.example.domain.model.SleepSoundMonitorConfig
import com.example.domain.model.SleepSoundSummaryCalculator
import com.example.sleep.BatteryMonitorStatus
import com.example.sleep.BatteryStatusReader
import com.example.sleep.SleepAudioTriggerEngine
import com.example.sleep.WavFileCodec
import com.example.sleep.YamnetCategoryMapper
import com.example.ui.lucid.SleepSoundMonitorSectionCard
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsUiState
import com.example.ui.theme.OniriaTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Calendar
import java.util.zip.ZipInputStream
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SleepSoundMonitorTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun appContext(): Application = ApplicationProvider.getApplicationContext()

    private fun makeToneChunk(
        amplitude: Int,
        sampleCount: Int = 1600,
        freqHz: Double = 440.0
    ): ShortArray {
        val sampleRate = SleepAudioTriggerEngine.SAMPLE_RATE_HZ.toDouble()
        return ShortArray(sampleCount) { i ->
            (sin(2.0 * PI * freqHz * i / sampleRate) * amplitude).roundToInt().toShort()
        }
    }

    @Test
    fun `default config is disabled with 20 min delay, medium sensitivity, and 15s clip clamped 10 to 30`() = runBlocking {
        val app = appContext()
        val db = Room.inMemoryDatabaseBuilder(app, DreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = SleepSoundRepository(app, db.sleepSoundEventDao())
            val initial = repo.getConfig()
            assertFalse(initial.enabled)
            assertEquals(20, initial.startDelayMinutes)
            assertEquals(SleepMonitorSensitivity.MEDIUM, initial.sensitivity)
            assertEquals(15, initial.clipDurationSeconds)

            repo.updateConfig {
                it.copy(
                    enabled = true,
                    startDelayMinutes = 250,
                    sensitivity = SleepMonitorSensitivity.HIGH,
                    clipDurationSeconds = 5
                )
            }
            val clampedLow = repo.getConfig()
            assertTrue(clampedLow.enabled)
            assertEquals(120, clampedLow.startDelayMinutes)
            assertEquals(SleepMonitorSensitivity.HIGH, clampedLow.sensitivity)
            assertEquals(10, clampedLow.clipDurationSeconds)

            repo.updateConfig { it.copy(clipDurationSeconds = 90) }
            assertEquals(30, repo.getConfig().clipDurationSeconds)
        } finally {
            db.close()
        }
    }

    @Test
    fun `trigger engine ignores steady background noise and captures 3s pre-roll plus clip on loud peak`() {
        val engine = SleepAudioTriggerEngine(
            sampleRate = 16_000,
            preRollSeconds = 3,
            clipDurationSeconds = 10,
            sensitivity = SleepMonitorSensitivity.MEDIUM,
            requiredTriggerFrames = 2,
            warmupFrames = 6
        )

        // Feed 5 seconds of quiet steady room tone (~ -50 dB -> amplitude ~100)
        val quietChunk = makeToneChunk(amplitude = 100, sampleCount = 1600)
        repeat(50) { idx ->
            val metrics = engine.processChunk(quietChunk, nowMillis = 1_000L + idx * 100L)
            assertFalse(metrics.isCapturingClip)
            assertEquals(null, metrics.completedClip)
        }

        // Now feed loud event (~ -12 dB -> amplitude ~8000) for 8 seconds (80 chunks of 100 ms)
        val loudChunk = makeToneChunk(amplitude = 8000, sampleCount = 1600)
        var captured: com.example.sleep.CompletedAudioClip? = null
        repeat(80) { idx ->
            val metrics = engine.processChunk(loudChunk, nowMillis = 10_000L + idx * 100L)
            if (metrics.completedClip != null) {
                captured = metrics.completedClip
            }
        }

        assertNotNull(captured)
        val clip = captured!!
        assertEquals(10, clip.durationSeconds)
        assertEquals(10 * 16_000, clip.samples.size)
        // Verify first 3 seconds came from pre-roll (quiet samples <= 120 amplitude)
        val maxPreRollAbs = clip.samples.take(16_000 * 2).maxOf { kotlin.math.abs(it.toInt()) }
        assertTrue("Expected 3s pre-roll to contain quiet audio before peak, got $maxPreRollAbs", maxPreRollAbs <= 150)
        // Verify later part of clip contains the loud trigger audio
        val maxLoudAbs = clip.samples.drop(16_000 * 4).maxOf { kotlin.math.abs(it.toInt()) }
        assertTrue("Expected trigger peak samples inside clip, got $maxLoudAbs", maxLoudAbs >= 7000)
    }

    @Test
    fun `wav codec round trip preserves pcm16 samples`() {
        val tempFile = File(appContext().cacheDir, "test_sleep_clip.wav")
        val input = ShortArray(1600) { i -> ((i * 17) % 10_000 - 5_000).toShort() }
        WavFileCodec.writePcm16Mono(tempFile, input, 16_000)
        val decoded = WavFileCodec.readPcm16Mono(tempFile)
        assertNotNull(decoded)
        assertEquals(input.size, decoded!!.size)
        assertTrue(input.contentEquals(decoded))
        tempFile.delete()
    }

    @Test
    fun `yamnet category mapper parses class map and classifies all 6 categories plus unidentified`() {
        val csv = appContext().assets.open("yamnet_class_map.csv")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val labels = YamnetCategoryMapper.parseClassMapCsv(csv)
        assertEquals(521, labels.size)
        assertEquals("Speech", labels[0])

        assertEquals(SleepSoundCategory.HUMAN_VOICE, YamnetCategoryMapper.classifyTopClass("Speech", 0.72f).category)
        assertEquals(SleepSoundCategory.SNORE_BREATHING, YamnetCategoryMapper.classifyTopClass("Snoring", 0.65f).category)
        assertEquals(SleepSoundCategory.ANIMAL, YamnetCategoryMapper.classifyTopClass("Dog", 0.81f).category)
        assertEquals(SleepSoundCategory.EXTERNAL_NOISE, YamnetCategoryMapper.classifyTopClass("Siren", 0.60f).category)
        assertEquals(SleepSoundCategory.BED_MOVEMENT, YamnetCategoryMapper.classifyTopClass("Rustle", 0.50f).category)
        assertEquals(SleepSoundCategory.INDISTINGUISHABLE, YamnetCategoryMapper.classifyTopClass("White noise", 0.55f).category)

        val lowConf = YamnetCategoryMapper.classifyTopClass("Speech", 0.14f, minConfidence = 0.25f)
        assertEquals(SleepSoundCategory.UNIDENTIFIED, lowConf.category)
        assertEquals("Speech", lowConf.yamnetLabel)
        assertEquals(0.14f, lowConf.confidence, 0.001f)

        // Multi-window aggregation should not dilute a 2s snoring burst inside a long clip
        val wQuiet = FloatArray(521) { 0.01f }.apply { this[494] = 0.90f } // Silence at index 494? Regardless, label "Silence" skipped
        val wSnore = FloatArray(521) { 0.01f }.apply { this[38] = 0.84f }  // Snoring = 38
        val agg = YamnetCategoryMapper.aggregateWindowScores(
            windowScores = listOf(wQuiet, wQuiet, wSnore, wSnore, wSnore, wQuiet, wQuiet),
            labels = labels,
            minConfidence = 0.25f
        )
        assertEquals(SleepSoundCategory.SNORE_BREATHING, agg.category)
        assertEquals("Snoring", agg.yamnetLabel)
        assertTrue(agg.confidence >= 0.80f)
    }

    @Test
    fun `migration from v6 to v7 preserves data and sleep sound repository CRUD deletes audio file`() = runBlocking {
        val app = appContext()
        val dbName = "migration_v6_v7_sleep_test.db"
        app.deleteDatabase(dbName)

        val config = SupportSQLiteOpenHelper.Configuration.builder(app)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(6) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `dreams` (
                            `id` TEXT NOT NULL, `titulo` TEXT NOT NULL, `relato` TEXT NOT NULL,
                            `fechaHora` INTEGER NOT NULL, `tipo` TEXT NOT NULL, `emociones` TEXT NOT NULL,
                            `customEmotions` TEXT NOT NULL DEFAULT '[]', `intensidad` INTEGER NOT NULL,
                            `claridad` INTEGER NOT NULL, `etiquetas` TEXT NOT NULL, `personas` TEXT NOT NULL,
                            `lugares` TEXT NOT NULL, `calidadSueno` INTEGER NOT NULL, `notas` TEXT NOT NULL,
                            `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deleted` INTEGER NOT NULL,
                            `syncStatus` TEXT NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `dream_drafts` (
                            `draftKey` TEXT NOT NULL, `dreamId` TEXT NOT NULL, `titulo` TEXT NOT NULL,
                            `relato` TEXT NOT NULL, `fechaHora` INTEGER NOT NULL, `tipo` TEXT NOT NULL,
                            `emociones` TEXT NOT NULL, `customEmotions` TEXT NOT NULL DEFAULT '[]',
                            `intensidad` INTEGER NOT NULL, `claridad` INTEGER NOT NULL,
                            `etiquetas` TEXT NOT NULL, `personas` TEXT NOT NULL, `lugares` TEXT NOT NULL,
                            `calidadSueno` INTEGER NOT NULL, `notas` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL,
                            PRIMARY KEY(`draftKey`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `meditation_sessions` (
                            `id` TEXT NOT NULL, `mode` TEXT NOT NULL, `soundscape` TEXT NOT NULL,
                            `durationMinutes` INTEGER NOT NULL, `completedSeconds` INTEGER NOT NULL,
                            `startedAtMillis` INTEGER NOT NULL, `completedAtMillis` INTEGER NOT NULL,
                            `updatedAtMillis` INTEGER NOT NULL, `deleted` INTEGER NOT NULL,
                            `syncStatus` TEXT NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `reality_check_logs` (
                            `id` TEXT NOT NULL, `challengeId` TEXT NOT NULL, `challengeText` TEXT NOT NULL,
                            `scheduledAtMillis` INTEGER NOT NULL, `respondedAtMillis` INTEGER NOT NULL,
                            `awareness` TEXT NOT NULL, `completed` INTEGER NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `lucid_morning_records` (
                            `id` TEXT NOT NULL, `nightStartMillis` INTEGER NOT NULL, `recordedAtMillis` INTEGER NOT NULL,
                            `wakeupCount` INTEGER NOT NULL, `recallNotes` TEXT NOT NULL, `summary` TEXT NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO dreams (id, titulo, relato, fechaHora, tipo, emociones, customEmotions, intensidad, claridad, etiquetas, personas, lugares, calidadSueno, notas, createdAt, updatedAt, deleted, syncStatus)
                        VALUES ('dream-v6-1', 'Sueño v6', 'Relato previo', 1700000000000, '${DreamType.NORMAL.name}', '["${DreamEmotion.CALMA.name}"]', '[]', 3, 3, '[]', '[]', '[]', 4, '', 1700000000000, 1700000000000, 0, 'PENDING')
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val v6Helper = FrameworkSQLiteOpenHelperFactory().create(config)
        v6Helper.writableDatabase.close()
        v6Helper.close()

        val migratedDb = Room.databaseBuilder(app, DreamDatabase::class.java, dbName)
            .addMigrations(
                DreamDatabase.MIGRATION_1_2,
                DreamDatabase.MIGRATION_2_3,
                DreamDatabase.MIGRATION_3_4,
                DreamDatabase.MIGRATION_4_5,
                DreamDatabase.MIGRATION_5_6,
                DreamDatabase.MIGRATION_6_7,
                DreamDatabase.MIGRATION_7_8,
                DreamDatabase.MIGRATION_8_9,
                DreamDatabase.MIGRATION_9_10
            )
            .allowMainThreadQueries()
            .build()

        try {
            assertNotNull(migratedDb.dreamDao().getDreamById("dream-v6-1"))
            val repo = SleepSoundRepository(app, migratedDb.sleepSoundEventDao())
            val wavFile = repo.createClipFile(1700000100000L, "ev-1")
            WavFileCodec.writePcm16Mono(wavFile, makeToneChunk(2000), 16_000)
            assertTrue(wavFile.exists())

            repo.saveEvent(
                SleepSoundEvent(
                    id = "ev-1",
                    recordedAtMillis = 1700000100000L,
                    durationSeconds = 15,
                    category = SleepSoundCategory.SNORE_BREATHING,
                    yamnetLabel = "Snoring",
                    confidence = 0.78f,
                    peakDb = -18f,
                    audioFilePath = wavFile.absolutePath,
                    starred = false
                )
            )
            repo.toggleStar("ev-1", true)
            val saved = repo.getAllEvents()
            assertEquals(1, saved.size)
            assertTrue(saved.first().starred)

            repo.deleteEvent("ev-1")
            assertEquals(0, repo.getAllEvents().size)
            assertFalse(wavFile.exists())
        } finally {
            migratedDb.close()
            app.deleteDatabase(dbName)
        }
    }

    @Test
    fun `summary calculator counts by type and hour and filters accurately`() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 2, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val t02 = cal.timeInMillis
        cal.set(Calendar.HOUR_OF_DAY, 4)
        val t04 = cal.timeInMillis

        val events = listOf(
            SleepSoundEvent("1", t02, 15, SleepSoundCategory.SNORE_BREATHING, "Snoring", 0.8f, -20f, "/a", starred = true),
            SleepSoundEvent("2", t02 + 60_000L, 10, SleepSoundCategory.HUMAN_VOICE, "Whispering", 0.6f, -25f, "/b", starred = false),
            SleepSoundEvent("3", t04, 20, SleepSoundCategory.SNORE_BREATHING, "Breathing", 0.55f, -30f, "/c", starred = false)
        )

        val summary = SleepSoundSummaryCalculator.summarize(events)
        assertEquals(3, summary.totalCount)
        assertEquals(1, summary.starredCount)
        assertEquals(2, summary.countsByCategory[SleepSoundCategory.SNORE_BREATHING])
        assertEquals(1, summary.countsByCategory[SleepSoundCategory.HUMAN_VOICE])
        assertEquals(2, summary.countsByHour.first { it.hourOfDay == 2 }.count)
        assertEquals(1, summary.countsByHour.first { it.hourOfDay == 4 }.count)

        assertEquals(2, SleepSoundSummaryCalculator.filter(events, SleepSoundCategory.SNORE_BREATHING, false).size)
        assertEquals(1, SleepSoundSummaryCalculator.filter(events, null, true).size)
    }

    @Test
    fun `battery reader detects low unplugged battery and clears warning when charging`() {
        val lowUnplugged = Intent(Intent.ACTION_BATTERY_CHANGED).apply {
            putExtra(BatteryManager.EXTRA_LEVEL, 12)
            putExtra(BatteryManager.EXTRA_SCALE, 100)
            putExtra(BatteryManager.EXTRA_PLUGGED, 0)
            putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_DISCHARGING)
        }
        val statusLow = BatteryStatusReader.fromIntent(lowUnplugged)
        assertEquals(12, statusLow.percent)
        assertFalse(statusLow.isCharging)
        assertTrue(statusLow.isLowAndUnplugged)

        val lowCharging = Intent(Intent.ACTION_BATTERY_CHANGED).apply {
            putExtra(BatteryManager.EXTRA_LEVEL, 12)
            putExtra(BatteryManager.EXTRA_SCALE, 100)
            putExtra(BatteryManager.EXTRA_PLUGGED, BatteryManager.BATTERY_PLUGGED_AC)
            putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_CHARGING)
        }
        val statusCharging = BatteryStatusReader.fromIntent(lowCharging)
        assertTrue(statusCharging.isCharging)
        assertFalse(statusCharging.isLowAndUnplugged)
    }

    @Test
    fun `full backup excludes sleep sound clips by default and includes when opted in`() = runBlocking {
        val app = appContext()
        val db = Room.inMemoryDatabaseBuilder(app, DreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val sleepRepo = SleepSoundRepository(app, db.sleepSoundEventDao())
        val clipFile = sleepRepo.createClipFile(1700000500000L, "clip-opt-in")
        WavFileCodec.writePcm16Mono(clipFile, makeToneChunk(3000), 16_000)

        try {
            sleepRepo.saveEvent(
                SleepSoundEvent(
                    id = "clip-opt-in",
                    recordedAtMillis = 1700000500000L,
                    durationSeconds = 15,
                    category = SleepSoundCategory.HUMAN_VOICE,
                    yamnetLabel = "Speech",
                    confidence = 0.85f,
                    peakDb = -16f,
                    audioFilePath = clipFile.absolutePath,
                    starred = true
                )
            )

            val backupManager = OniriaFullBackupManager(
                context = app,
                dreamDao = db.dreamDao(),
                meditationSessionDao = db.meditationSessionDao(),
                lucidNightRepository = LucidNightRepository(app),
                realityCheckRepository = RealityCheckRepository(app, db.realityCheckDao()),
                sleepSoundRepository = sleepRepo
            )

            val excludedZipBytes = ByteArrayOutputStream().use { out ->
                backupManager.exportAllToZip(out, includeSleepSoundClips = false)
                out.toByteArray()
            }
            val excludedEntries = listZipEntries(excludedZipBytes)
            assertFalse(excludedEntries.contains("sonidos_noche.json"))
            assertFalse(excludedEntries.any { it.contains("sleep_sound_clips") })

            val includedZipBytes = ByteArrayOutputStream().use { out ->
                backupManager.exportAllToZip(out, includeSleepSoundClips = true)
                out.toByteArray()
            }
            val includedEntries = listZipEntries(includedZipBytes)
            assertTrue(includedEntries.contains("sonidos_noche.json"))
            assertTrue(includedEntries.any { it.endsWith(clipFile.name) })

            // Test restore into fresh DB without duplicating
            val targetDb = Room.inMemoryDatabaseBuilder(app, DreamDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            val targetSleepRepo = SleepSoundRepository(app, targetDb.sleepSoundEventDao())
            val targetManager = OniriaFullBackupManager(
                context = app,
                dreamDao = targetDb.dreamDao(),
                meditationSessionDao = targetDb.meditationSessionDao(),
                lucidNightRepository = LucidNightRepository(app),
                realityCheckRepository = RealityCheckRepository(app, targetDb.realityCheckDao()),
                sleepSoundRepository = targetSleepRepo
            )
            targetManager.importAllFromZip(ByteArrayInputStream(includedZipBytes)).getOrThrow()
            targetManager.importAllFromZip(ByteArrayInputStream(includedZipBytes)).getOrThrow()
            assertEquals(1, targetSleepRepo.getAllEvents().size)
            targetDb.close()
        } finally {
            clipFile.delete()
            db.close()
        }
    }

    @Test
    fun `sleep sound UI shows mic explanation, Xiaomi warning, low battery banner, and timeline actions`() {
        val sampleEvents = listOf(
            SleepSoundEvent(
                id = "ev-ui-1",
                recordedAtMillis = 1700000000000L,
                durationSeconds = 15,
                category = SleepSoundCategory.SNORE_BREATHING,
                yamnetLabel = "Snoring",
                confidence = 0.82f,
                peakDb = -18f,
                audioFilePath = "",
                starred = false
            )
        )
        var starredId: String? = null
        var deletedId: String? = null

        composeRule.setContent {
            OniriaTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    SleepSoundMonitorSectionCard(
                        config = SleepSoundMonitorConfig(
                            enabled = true,
                            startDelayMinutes = 20,
                            sensitivity = SleepMonitorSensitivity.MEDIUM,
                            clipDurationSeconds = 15
                        ),
                        runtimeState = SleepMonitorRuntimeState(),
                        events = sampleEvents,
                        filteredEvents = sampleEvents,
                        summary = SleepSoundSummaryCalculator.summarize(sampleEvents),
                        selectedCategoryFilter = null,
                        starredOnlyFilter = false,
                        playingEventId = null,
                        onToggleEnabled = {},
                        onStartDelayChange = {},
                        onSensitivityChange = {},
                        onClipDurationChange = {},
                        onStopMonitorNow = {},
                        onPlayOrStopEvent = {},
                        onToggleStarEvent = { starredId = it.id },
                        onDeleteEvent = { deletedId = it.id },
                        onSelectCategoryFilter = {},
                        onToggleStarredOnlyFilter = {},
                        batteryStatusOverride = BatteryMonitorStatus(
                            percent = 11,
                            isCharging = false,
                            isLowAndUnplugged = true
                        )
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("sound_low_battery_warning").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sound_delay_value_text").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sound_xiaomi_warning_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sound_summary_by_type_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sound_event_row_ev-ui-1").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Ronquido o respiración")[0].assertIsDisplayed()

        composeRule.onNodeWithTag("sound_star_ev-ui-1").performScrollTo().performClick()
        composeRule.onNodeWithTag("sound_delete_ev-ui-1").performScrollTo().performClick()
        assertEquals("ev-ui-1", starredId)
        assertEquals("ev-ui-1", deletedId)

        // Tap microphone permission rationale trigger
        composeRule.onNodeWithTag("sound_explain_mic_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sound_mic_rationale_allow_button").assertIsDisplayed()
    }

    @Test
    fun `settings export dialog has opt-in sleep sounds checkbox unchecked by default`() {
        composeRule.setContent {
            OniriaTheme {
                SettingsScreen(
                    uiState = SettingsUiState(activeDreamCount = 1),
                    onBackClick = {},
                    onDefaultTypeSelected = {},
                    onShowStatsBannerChange = {},
                    onApiBaseUrlChange = {},
                    onAltApiBaseUrlChange = {},
                    onApiTokenChange = {},
                    onAutoSyncChange = {},
                    onTestConnectionClick = {},
                    onSyncNowClick = {},
                    onAppLockToggle = {},
                    onSaveAppPin = {},
                    onClearAppPin = {},
                    onLockNowClick = {},
                    onRestoreDream = {},
                    onPermanentDeleteDream = {},
                    onEmptyTrash = {},
                    onExportJson = { "{}" },
                    onImportJson = { Result.success(ImportResult(0, 0, 0)) }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("export_all_zip_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("export_include_sleep_sounds_checkbox")
            .assertIsDisplayed()
            .assertIsOff()
    }

    private fun listZipEntries(bytes: ByteArray): Set<String> {
        val entries = LinkedHashSet<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries.add(entry.name)
                zip.closeEntry()
            }
        }
        return entries
    }
}
