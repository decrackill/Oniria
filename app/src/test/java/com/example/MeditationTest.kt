package com.example

import android.app.Application
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DreamDatabase
import com.example.data.remote.MeditationRemoteDataSource
import com.example.data.repository.MeditationConfig
import com.example.data.repository.MeditationRepository
import com.example.domain.model.AmbientSoundscape
import com.example.domain.model.BreathingPhaseKind
import com.example.domain.model.MeditationContent
import com.example.domain.model.MeditationMode
import com.example.domain.model.MeditationSessionRecord
import com.example.domain.model.MeditationStreakCalculator
import com.example.domain.model.SyncResult
import com.example.domain.model.SyncStatus
import com.example.domain.model.ThirdEyeBackdropMix
import com.example.domain.model.ThirdEyeFrequency
import com.example.meditation.MeditationAudioEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MeditationTest {

    private fun dayMillis(dayOfMonth: Int, hour: Int = 22, minute: Int = 0): Long {
        return Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, dayOfMonth, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `breathing 4-6 alternates 4s inhale and 6s exhale with accurate countdown`() {
        val start = MeditationContent.breathingSnapshotAt(MeditationMode.BREATHING_4_6, 0L)
        assertEquals(BreathingPhaseKind.INHALE, start.phase.kind)
        assertEquals(4, start.secondsRemainingInPhase)

        val midInhale = MeditationContent.breathingSnapshotAt(MeditationMode.BREATHING_4_6, 2_500L)
        assertEquals(BreathingPhaseKind.INHALE, midInhale.phase.kind)
        assertEquals(2, midInhale.secondsRemainingInPhase)

        val startExhale = MeditationContent.breathingSnapshotAt(MeditationMode.BREATHING_4_6, 4_000L)
        assertEquals(BreathingPhaseKind.EXHALE, startExhale.phase.kind)
        assertEquals(6, startExhale.secondsRemainingInPhase)

        // Wraps cleanly at 10s cycle boundary
        val nextCycle = MeditationContent.breathingSnapshotAt(MeditationMode.BREATHING_4_6, 10_000L)
        assertEquals(BreathingPhaseKind.INHALE, nextCycle.phase.kind)
        assertEquals(4, nextCycle.secondsRemainingInPhase)
    }

    @Test
    fun `box breathing 4-4-4-4 cycles across all 4 phases`() {
        val phases = (0..3).map { idx ->
            MeditationContent.breathingSnapshotAt(MeditationMode.BREATHING_BOX, idx * 4_000L).phase.kind
        }
        assertEquals(
            listOf(
                BreathingPhaseKind.INHALE,
                BreathingPhaseKind.HOLD_FULL,
                BreathingPhaseKind.EXHALE,
                BreathingPhaseKind.HOLD_EMPTY
            ),
            phases
        )
        assertEquals(listOf(5, 10, 15, 20), MeditationContent.AVAILABLE_DURATIONS_MINUTES)
    }

    @Test
    fun `box breathing transitions cleanly at seconds 0, 4, 8, 12, and 16`() {
        val t0 = MeditationContent.breathingSnapshotAt(MeditationMode.BREATHING_BOX, 0L)
        assertEquals(0, t0.phaseIndex)
        assertEquals(BreathingPhaseKind.INHALE, t0.phase.kind)
        assertEquals("Inhala", t0.phase.label)
        assertEquals(4, t0.secondsRemainingInPhase)
        assertEquals(0f, t0.phaseProgress, 0.001f)

        val t4 = MeditationContent.breathingSnapshotAt(MeditationMode.BREATHING_BOX, 4_000L)
        assertEquals(1, t4.phaseIndex)
        assertEquals(BreathingPhaseKind.HOLD_FULL, t4.phase.kind)
        assertEquals("Mantén", t4.phase.label)
        assertEquals(4, t4.secondsRemainingInPhase)
        assertEquals(0f, t4.phaseProgress, 0.001f)

        val t8 = MeditationContent.breathingSnapshotAt(MeditationMode.BREATHING_BOX, 8_000L)
        assertEquals(2, t8.phaseIndex)
        assertEquals(BreathingPhaseKind.EXHALE, t8.phase.kind)
        assertEquals("Exhala", t8.phase.label)
        assertEquals(4, t8.secondsRemainingInPhase)
        assertEquals(0f, t8.phaseProgress, 0.001f)

        val t12 = MeditationContent.breathingSnapshotAt(MeditationMode.BREATHING_BOX, 12_000L)
        assertEquals(3, t12.phaseIndex)
        assertEquals(BreathingPhaseKind.HOLD_EMPTY, t12.phase.kind)
        assertEquals("Mantén", t12.phase.label)
        assertEquals(4, t12.secondsRemainingInPhase)
        assertEquals(0f, t12.phaseProgress, 0.001f)

        val t16 = MeditationContent.breathingSnapshotAt(MeditationMode.BREATHING_BOX, 16_000L)
        assertEquals(0, t16.phaseIndex)
        assertEquals(BreathingPhaseKind.INHALE, t16.phase.kind)
        assertEquals("Inhala", t16.phase.label)
        assertEquals(4, t16.secondsRemainingInPhase)
        assertEquals(0f, t16.phaseProgress, 0.001f)
    }

    @Test
    fun `body scan and sleep visualization provide Spanish step-by-step progression`() {
        val bodySteps = MeditationContent.stepsFor(MeditationMode.BODY_SCAN)
        val vizSteps = MeditationContent.stepsFor(MeditationMode.SLEEP_VISUALIZATION)
        assertTrue(bodySteps.size >= 6)
        assertTrue(vizSteps.size >= 5)

        val totalMs = 10 * 60_000L
        assertEquals(0, MeditationContent.stepIndexAt(MeditationMode.BODY_SCAN, 0L, totalMs))
        assertEquals(
            bodySteps.lastIndex,
            MeditationContent.stepIndexAt(MeditationMode.BODY_SCAN, totalMs - 100L, totalMs)
        )
    }

    @Test
    fun `procedural audio synthesizer generates valid offline PCM bells and loops`() {
        val bell = MeditationAudioEngine.synthesizeBellPcm16()
        assertTrue(bell.size > MeditationAudioEngine.SAMPLE_RATE * 3)
        assertTrue(bell.any { abs(it.toInt()) > 500 })

        assertEquals(0, MeditationAudioEngine.synthesizeSoundscapeLoopPcm16(AmbientSoundscape.SILENCE).size)
        listOf(
            AmbientSoundscape.SOFT_RAIN,
            AmbientSoundscape.NIGHT_WAVES,
            AmbientSoundscape.LUNAR_HUM
        ).forEach { sound ->
            val loop = MeditationAudioEngine.synthesizeSoundscapeLoopPcm16(sound)
            assertTrue(loop.size >= MeditationAudioEngine.SAMPLE_RATE * 8)
            assertTrue(loop.any { abs(it.toInt()) > 100 })
        }
    }

    @Test
    fun `streak calculator computes current streak, best streak, and total minutes`() {
        val now = dayMillis(15, hour = 21)

        // Empty history
        assertEquals(0, MeditationStreakCalculator.calculate(emptyList(), now).currentStreakDays)

        // Consecutive sessions on Dec 13, 14 (two sessions), 15 -> streak = 3
        val streakToday = listOf(
            MeditationSessionRecord(
                mode = MeditationMode.BREATHING_4_6,
                soundscape = AmbientSoundscape.SOFT_RAIN,
                durationMinutes = 10,
                completedSeconds = 600,
                startedAtMillis = dayMillis(13) - 600_000L,
                completedAtMillis = dayMillis(13)
            ),
            MeditationSessionRecord(
                mode = MeditationMode.BODY_SCAN,
                soundscape = AmbientSoundscape.SILENCE,
                durationMinutes = 15,
                completedSeconds = 900,
                startedAtMillis = dayMillis(14, 21) - 900_000L,
                completedAtMillis = dayMillis(14, 21)
            ),
            MeditationSessionRecord(
                mode = MeditationMode.SLEEP_VISUALIZATION,
                soundscape = AmbientSoundscape.NIGHT_WAVES,
                durationMinutes = 5,
                completedSeconds = 300,
                startedAtMillis = dayMillis(14, 23) - 300_000L,
                completedAtMillis = dayMillis(14, 23)
            ),
            MeditationSessionRecord(
                mode = MeditationMode.BREATHING_BOX,
                soundscape = AmbientSoundscape.LUNAR_HUM,
                durationMinutes = 20,
                completedSeconds = 1200,
                startedAtMillis = dayMillis(15) - 1200_000L,
                completedAtMillis = dayMillis(15)
            )
        )
        val statsToday = MeditationStreakCalculator.calculate(streakToday, now)
        assertEquals(3, statsToday.currentStreakDays)
        assertEquals(3, statsToday.bestStreakDays)
        assertEquals(4, statsToday.totalSessions)
        assertEquals(50, statsToday.totalMinutes)

        // Yesterday-only streak still active before tonight's session; older 4-day run preserved as bestStreak
        val withYesterdayAnchor = listOf(
            // Older 4-day run: Dec 5..8
            5, 6, 7, 8,
            // Recent run ending yesterday (Dec 13, 14)
            13, 14
        ).map { day ->
            MeditationSessionRecord(
                mode = MeditationMode.BREATHING_4_6,
                soundscape = AmbientSoundscape.SOFT_RAIN,
                durationMinutes = 10,
                completedSeconds = 600,
                startedAtMillis = dayMillis(day) - 600_000L,
                completedAtMillis = dayMillis(day)
            )
        }
        val statsYesterday = MeditationStreakCalculator.calculate(withYesterdayAnchor, now)
        assertEquals(2, statsYesterday.currentStreakDays)
        assertEquals(4, statsYesterday.bestStreakDays)
    }

    @Test
    fun `room migration 2 to 3 preserves dreams and persists meditation sessions`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "migration_v2_v3_oniria.db"
        context.deleteDatabase(dbName)

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `dreams` (
                            `id` TEXT NOT NULL, `titulo` TEXT NOT NULL, `relato` TEXT NOT NULL,
                            `fechaHora` INTEGER NOT NULL, `tipo` TEXT NOT NULL, `emociones` TEXT NOT NULL,
                            `intensidad` INTEGER NOT NULL, `claridad` INTEGER NOT NULL,
                            `etiquetas` TEXT NOT NULL, `personas` TEXT NOT NULL, `lugares` TEXT NOT NULL,
                            `calidadSueno` INTEGER NOT NULL, `notas` TEXT NOT NULL,
                            `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL,
                            `deleted` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `dream_drafts` (
                            `draftKey` TEXT NOT NULL, `dreamId` TEXT NOT NULL, `titulo` TEXT NOT NULL,
                            `relato` TEXT NOT NULL, `fechaHora` INTEGER NOT NULL, `tipo` TEXT NOT NULL,
                            `emociones` TEXT NOT NULL, `intensidad` INTEGER NOT NULL, `claridad` INTEGER NOT NULL,
                            `etiquetas` TEXT NOT NULL, `personas` TEXT NOT NULL, `lugares` TEXT NOT NULL,
                            `calidadSueno` INTEGER NOT NULL, `notas` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL,
                            PRIMARY KEY(`draftKey`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO `dreams` VALUES (
                            'dream-v2-1', 'Sueño v2', 'Preservado al migrar a v3',
                            1700000000000, 'LUCIDO', '["PAZ"]', 4, 5,
                            '["calma"]', '[]', '["Mar"]', 5, '',
                            1700000000000, 1700000000000, 0, 'SYNCED'
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val v2Helper = FrameworkSQLiteOpenHelperFactory().create(config)
        v2Helper.writableDatabase.close()
        v2Helper.close()

        val migratedDb = Room.databaseBuilder(context, DreamDatabase::class.java, dbName)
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
            val dream = migratedDb.dreamDao().getDreamById("dream-v2-1")
            assertNotNull(dream)
            assertEquals("Sueño v2", dream?.titulo)

            val medRepo = MeditationRepository(context, migratedDb.meditationSessionDao())
            val record = MeditationSessionRecord(
                id = "med-session-1",
                mode = MeditationMode.SLEEP_VISUALIZATION,
                soundscape = AmbientSoundscape.NIGHT_WAVES,
                durationMinutes = 15,
                completedSeconds = 900,
                startedAtMillis = dayMillis(15, 22, 0),
                completedAtMillis = dayMillis(15, 22, 15)
            )
            medRepo.recordSession(record)

            val saved = medRepo.sessionsFlow.first()
            assertEquals(1, saved.size)
            assertEquals(MeditationMode.SLEEP_VISUALIZATION, saved.first().mode)
            assertEquals(AmbientSoundscape.NIGHT_WAVES, saved.first().soundscape)
            assertEquals(900, saved.first().completedSeconds)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `third eye guide covers posture, breathing, brow focus without strain, and indigo visualization`() {
        val steps = MeditationContent.stepsFor(MeditationMode.THIRD_EYE)
        assertTrue(steps.size >= 5)
        val combinedText = steps.joinToString(" ") { "${it.title} ${it.instruction}".lowercase() }
        assertTrue(combinedText.contains("postura"))
        assertTrue(combinedText.contains("respiración"))
        assertTrue(combinedText.contains("entrecejo"))
        assertTrue(combinedText.contains("sin forzar la vista"))
        assertTrue(combinedText.contains("índigo"))

        val totalMs = 10 * 60_000L
        assertEquals(0, MeditationContent.stepIndexAt(MeditationMode.THIRD_EYE, 0L, totalMs))
        assertEquals(
            steps.lastIndex,
            MeditationContent.stepIndexAt(MeditationMode.THIRD_EYE, totalMs - 100L, totalMs)
        )
    }

    @Test
    fun `third eye pure tones generate symmetric stereo PCM and require no headphones`() {
        val pureTones = listOf(
            ThirdEyeFrequency.TONE_432 to 432.0,
            ThirdEyeFrequency.TONE_528 to 528.0,
            ThirdEyeFrequency.TONE_852 to 852.0,
            ThirdEyeFrequency.TONE_963 to 963.0
        )

        pureTones.forEach { (freq, expectedHz) ->
            assertEquals(expectedHz, freq.baseHz, 0.01)
            assertFalse(freq.requiresHeadphones)

            val pcm = MeditationAudioEngine.synthesizeThirdEyeStereoLoopPcm16(
                frequency = freq,
                backdropMix = ThirdEyeBackdropMix.NONE
            )
            assertEquals(MeditationAudioEngine.SAMPLE_RATE * 2 * 2, pcm.size)
            assertTrue(pcm.any { abs(it.toInt()) > 500 })

            // Pure tone without stereo difference should be identical on Left and Right channels
            for (frame in 0 until 500) {
                assertEquals(pcm[frame * 2], pcm[frame * 2 + 1])
            }
        }
    }

    @Test
    fun `third eye binaurals use 200 Hz carrier with distinct L and R channels and mix with rain or waves`() {
        val binaurals = listOf(
            ThirdEyeFrequency.BINAURAL_THETA_6 to 6.0,
            ThirdEyeFrequency.BINAURAL_ALPHA_10 to 10.0,
            ThirdEyeFrequency.BINAURAL_DELTA_2 to 2.0
        )

        binaurals.forEach { (freq, expectedBeat) ->
            assertEquals(200.0, freq.baseHz, 0.01)
            assertEquals(expectedBeat, freq.beatHz, 0.01)
            assertTrue(freq.requiresHeadphones)

            val pcm = MeditationAudioEngine.synthesizeThirdEyeStereoLoopPcm16(
                frequency = freq,
                backdropMix = ThirdEyeBackdropMix.NONE
            )
            assertEquals(MeditationAudioEngine.SAMPLE_RATE * 2 * 2, pcm.size)

            // Left (200 Hz) and Right (200 + beatHz) must diverge across frames
            val diffCount = (0 until 2_000).count { frame ->
                abs(pcm[frame * 2].toInt() - pcm[frame * 2 + 1].toInt()) > 50
            }
            assertTrue(diffCount > 500)
        }

        // Silence + no backdrop yields empty buffer
        assertEquals(
            0,
            MeditationAudioEngine.synthesizeThirdEyeStereoLoopPcm16(
                frequency = ThirdEyeFrequency.SILENCE,
                backdropMix = ThirdEyeBackdropMix.NONE
            ).size
        )

        // Mixing with rain (8s stereo) and waves (11s stereo)
        val rainMix = MeditationAudioEngine.synthesizeThirdEyeStereoLoopPcm16(
            frequency = ThirdEyeFrequency.BINAURAL_THETA_6,
            backdropMix = ThirdEyeBackdropMix.SOFT_RAIN
        )
        assertEquals(MeditationAudioEngine.SAMPLE_RATE * 8 * 2, rainMix.size)

        val wavesMix = MeditationAudioEngine.synthesizeThirdEyeStereoLoopPcm16(
            frequency = ThirdEyeFrequency.TONE_528,
            backdropMix = ThirdEyeBackdropMix.NIGHT_WAVES
        )
        assertEquals(MeditationAudioEngine.SAMPLE_RATE * 11 * 2, wavesMix.size)
    }

    @Test
    fun `third eye repository defaults to low volume and persists settings and sessions`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, DreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            val repo = MeditationRepository(context, db.meditationSessionDao())
            val defaults = MeditationConfig()
            assertEquals(0.22f, defaults.thirdEyeVolume, 0.001f)
            assertTrue(defaults.thirdEyeVolume <= 0.30f)

            repo.setMode(MeditationMode.THIRD_EYE)
            repo.setThirdEyeFrequency(ThirdEyeFrequency.BINAURAL_ALPHA_10)
            repo.setThirdEyeBackdropMix(ThirdEyeBackdropMix.NIGHT_WAVES)
            repo.setThirdEyeVolume(0.35f)

            val updated = repo.configFlow.first()
            assertEquals(MeditationMode.THIRD_EYE, updated.selectedMode)
            assertEquals(ThirdEyeFrequency.BINAURAL_ALPHA_10, updated.thirdEyeFrequency)
            assertEquals(ThirdEyeBackdropMix.NIGHT_WAVES, updated.thirdEyeBackdropMix)
            assertEquals(0.35f, updated.thirdEyeVolume, 0.001f)

            repo.recordSession(
                MeditationSessionRecord(
                    id = "third-eye-1",
                    mode = MeditationMode.THIRD_EYE,
                    soundscape = AmbientSoundscape.NIGHT_WAVES,
                    durationMinutes = 10,
                    completedSeconds = 600,
                    startedAtMillis = dayMillis(15, 22, 0),
                    completedAtMillis = dayMillis(15, 22, 10)
                )
            )
            val saved = repo.sessionsFlow.first()
            assertTrue(saved.any { it.id == "third-eye-1" && it.mode == MeditationMode.THIRD_EYE })
        } finally {
            db.close()
        }
    }

    @Test
    fun `libre duration allows 0 minutes and advances guided steps every 90 seconds`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, DreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = MeditationRepository(context, db.meditationSessionDao())
            repo.setDurationMinutes(MeditationContent.FREE_DURATION_MINUTES)
            assertEquals(MeditationContent.FREE_DURATION_MINUTES, repo.configFlow.first().selectedDurationMinutes)

            assertEquals(0, MeditationContent.stepIndexAt(MeditationMode.BODY_SCAN, 0L, 0L))
            assertEquals(1, MeditationContent.stepIndexAt(MeditationMode.BODY_SCAN, 90_000L, 0L))
            assertEquals(2, MeditationContent.stepIndexAt(MeditationMode.BODY_SCAN, 180_000L, 0L))
        } finally {
            db.close()
        }
    }

    @Test
    fun `room migration 3 to 4 preserves meditation sessions and adds sync columns`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "migration_v3_v4_oniria.db"
        context.deleteDatabase(dbName)

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `dreams` (
                            `id` TEXT NOT NULL, `titulo` TEXT NOT NULL, `relato` TEXT NOT NULL,
                            `fechaHora` INTEGER NOT NULL, `tipo` TEXT NOT NULL, `emociones` TEXT NOT NULL,
                            `intensidad` INTEGER NOT NULL, `claridad` INTEGER NOT NULL,
                            `etiquetas` TEXT NOT NULL, `personas` TEXT NOT NULL, `lugares` TEXT NOT NULL,
                            `calidadSueno` INTEGER NOT NULL, `notas` TEXT NOT NULL,
                            `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL,
                            `deleted` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `dream_drafts` (
                            `draftKey` TEXT NOT NULL, `dreamId` TEXT NOT NULL, `titulo` TEXT NOT NULL,
                            `relato` TEXT NOT NULL, `fechaHora` INTEGER NOT NULL, `tipo` TEXT NOT NULL,
                            `emociones` TEXT NOT NULL, `intensidad` INTEGER NOT NULL, `claridad` INTEGER NOT NULL,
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
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO `meditation_sessions` VALUES (
                            'med-v3-1', 'BREATHING_4_6', 'SOFT_RAIN', 10, 600,
                            1700000000000, 1700000600000
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val v3Helper = FrameworkSQLiteOpenHelperFactory().create(config)
        v3Helper.writableDatabase.close()
        v3Helper.close()

        val migratedDb = Room.databaseBuilder(context, DreamDatabase::class.java, dbName)
            .addMigrations(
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
            val existing = migratedDb.meditationSessionDao().getById("med-v3-1")
            assertNotNull(existing)
            assertEquals(1700000600000L, existing?.updatedAtMillis)
            assertFalse(existing?.deleted ?: true)
            assertEquals(SyncStatus.PENDING, existing?.syncStatus)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `meditation sync keeps sessions PENDING when offline and merges by updatedAt when online`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, DreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        var nextResult: Result<List<MeditationSessionRecord>> = Result.failure(IllegalStateException("Offline"))
        var pushedSessions: List<MeditationSessionRecord> = emptyList()
        val fakeRemote = object : MeditationRemoteDataSource {
            override suspend fun syncMeditations(
                sessions: List<MeditationSessionRecord>,
                primaryUrl: String,
                altUrl: String,
                token: String
            ): Result<List<MeditationSessionRecord>> {
                pushedSessions = sessions
                return nextResult
            }
        }

        try {
            val repo = MeditationRepository(context, db.meditationSessionDao(), fakeRemote)
            val freeSession = MeditationSessionRecord(
                id = "free-1",
                mode = MeditationMode.BREATHING_BOX,
                soundscape = AmbientSoundscape.NIGHT_WAVES,
                durationMinutes = MeditationContent.FREE_DURATION_MINUTES,
                completedSeconds = 185,
                startedAtMillis = 1_700_000_000_000L,
                completedAtMillis = 1_700_000_185_000L,
                updatedAtMillis = 1_700_000_185_000L
            )
            repo.recordSession(freeSession)
            assertEquals(1, repo.pendingSyncCountFlow.first())

            // Offline -> error, still PENDING
            val offlineSync = repo.syncWithRemote("http://127.0.0.1:9999", "", "tok")
            assertTrue(offlineSync is SyncResult.Error)
            assertEquals(1, repo.pendingSyncCountFlow.first())
            assertEquals(SyncStatus.PENDING, db.meditationSessionDao().getById("free-1")?.syncStatus)

            // Online -> returns server session + echoed local session; conflict winner by higher updatedAt
            val serverNew = MeditationSessionRecord(
                id = "remote-2",
                mode = MeditationMode.THIRD_EYE,
                soundscape = AmbientSoundscape.SOFT_RAIN,
                durationMinutes = 15,
                completedSeconds = 900,
                startedAtMillis = 1_700_001_000_000L,
                completedAtMillis = 1_700_001_900_000L,
                updatedAtMillis = 1_700_001_900_000L,
                deleted = false,
                syncStatus = SyncStatus.SYNCED
            )
            nextResult = Result.success(listOf(freeSession.copy(syncStatus = SyncStatus.SYNCED), serverNew))

            val onlineSync = repo.syncWithRemote("http://127.0.0.1:9999", "", "tok")
            assertTrue(onlineSync is SyncResult.Success)
            assertEquals(1, pushedSessions.size)
            assertEquals(0, repo.pendingSyncCountFlow.first())
            assertEquals(2, repo.sessionsFlow.first().size)

            // Soft-delete marks PENDING until synced
            repo.deleteSession("remote-2")
            assertEquals(1, repo.pendingSyncCountFlow.first())
            assertEquals(1, repo.sessionsFlow.first().size)
            assertTrue(db.meditationSessionDao().getById("remote-2")?.deleted == true)
        } finally {
            db.close()
        }
    }
}
