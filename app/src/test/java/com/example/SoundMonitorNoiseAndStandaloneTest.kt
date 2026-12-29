package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.example.domain.model.SleepMonitorRuntimeState
import com.example.domain.model.SleepMonitorSensitivity
import com.example.domain.model.SleepSoundCategory
import com.example.domain.model.SleepSoundDuplicateNoisePlanner
import com.example.domain.model.SleepSoundEvent
import com.example.domain.model.SleepSoundMonitorConfig
import com.example.sleep.CompletedAudioClip
import com.example.sleep.InMemoryMicStateStore
import com.example.sleep.MicOwner
import com.example.sleep.MicrophoneCoordinator
import com.example.sleep.SleepAudioTriggerEngine
import com.example.sleep.YamnetCategoryMapper
import com.example.sleep.YamnetClassificationResult
import com.example.ui.lucid.SoundMonitorScreen
import com.example.ui.lucid.SoundMonitorUiState
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.OniriaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SoundMonitorNoiseAndStandaloneTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `constant fan or street noise produces zero saved clips`() {
        val engine = SleepAudioTriggerEngine(
            sampleRate = 16_000,
            preRollSeconds = 3,
            clipDurationSeconds = 10,
            sensitivity = SleepMonitorSensitivity.MEDIUM,
            requiredTriggerFrames = 5,
            warmupFrames = 10,
            cooldownFramesAfterClip = 10,
            backgroundWindowSeconds = 60,
            minPauseBetweenClipsSeconds = 20,
            maxClipsPerHour = 12,
            maxMergedClipSeconds = 60
        )

        val fanFrame = generateSineWave(sampleCount = 1_600, amplitude = 2_400.0, frequencyHz = 90.0)
        val captured = mutableListOf<CompletedAudioClip>()

        // Simulate 3 full minutes of steady constant fan noise (1800 frames of 100 ms)
        repeat(1_800) { idx ->
            val result = engine.processChunk(fanFrame, nowMillis = idx * 100L)
            result.completedClip?.let { captured.add(it) }
        }

        assertEquals("Constant background noise must save 0 clips", 0, captured.size)
    }

    @Test
    fun `isolated bang saves exactly one clip`() {
        val engine = SleepAudioTriggerEngine(
            sampleRate = 16_000,
            preRollSeconds = 3,
            clipDurationSeconds = 10,
            sensitivity = SleepMonitorSensitivity.MEDIUM,
            requiredTriggerFrames = 5,
            warmupFrames = 10,
            cooldownFramesAfterClip = 10,
            backgroundWindowSeconds = 60,
            minPauseBetweenClipsSeconds = 20,
            maxClipsPerHour = 12,
            maxMergedClipSeconds = 60
        )

        val quiet = generateSineWave(sampleCount = 1_600, amplitude = 60.0, frequencyHz = 120.0)
        val bang = generateSineWave(sampleCount = 1_600, amplitude = 16_000.0, frequencyHz = 420.0)
        val captured = mutableListOf<CompletedAudioClip>()
        var frameIdx = 0

        // 5 s quiet floor
        repeat(50) {
            engine.processChunk(quiet, nowMillis = frameIdx++ * 100L).completedClip?.let(captured::add)
        }
        // Single 0.8 s bang (>= 0.5 s minimum event duration)
        repeat(8) {
            engine.processChunk(bang, nowMillis = frameIdx++ * 100L).completedClip?.let(captured::add)
        }
        // 40 s quiet afterwards
        repeat(400) {
            engine.processChunk(quiet, nowMillis = frameIdx++ * 100L).completedClip?.let(captured::add)
        }

        assertEquals("Isolated bang must produce exactly 1 clip", 1, captured.size)
        assertEquals(1, captured.first().mergedEventsCount)
    }

    @Test
    fun `consecutive noises separated by short quiet gaps merge into one clip`() {
        val engine = SleepAudioTriggerEngine(
            sampleRate = 16_000,
            preRollSeconds = 3,
            clipDurationSeconds = 10,
            sensitivity = SleepMonitorSensitivity.MEDIUM,
            requiredTriggerFrames = 5,
            warmupFrames = 10,
            cooldownFramesAfterClip = 10,
            backgroundWindowSeconds = 60,
            minPauseBetweenClipsSeconds = 20,
            maxClipsPerHour = 12,
            maxMergedClipSeconds = 60
        )

        val quiet = generateSineWave(sampleCount = 1_600, amplitude = 60.0, frequencyHz = 120.0)
        val noise = generateSineWave(sampleCount = 1_600, amplitude = 15_000.0, frequencyHz = 360.0)
        val captured = mutableListOf<CompletedAudioClip>()
        var frameIdx = 0

        // Warm up quiet floor (4 s)
        repeat(40) {
            engine.processChunk(quiet, nowMillis = frameIdx++ * 100L).completedClip?.let(captured::add)
        }
        // Burst 1 (0.7 s)
        repeat(7) {
            engine.processChunk(noise, nowMillis = frameIdx++ * 100L).completedClip?.let(captured::add)
        }
        // Short gap (1.5 s)
        repeat(15) {
            engine.processChunk(quiet, nowMillis = frameIdx++ * 100L).completedClip?.let(captured::add)
        }
        // Burst 2 (0.8 s)
        repeat(8) {
            engine.processChunk(noise, nowMillis = frameIdx++ * 100L).completedClip?.let(captured::add)
        }
        // Short gap (1.5 s)
        repeat(15) {
            engine.processChunk(quiet, nowMillis = frameIdx++ * 100L).completedClip?.let(captured::add)
        }
        // Burst 3 (0.7 s)
        repeat(7) {
            engine.processChunk(noise, nowMillis = frameIdx++ * 100L).completedClip?.let(captured::add)
        }
        // Quiet tail (25 s) so merged clip completes cleanly
        repeat(250) {
            engine.processChunk(quiet, nowMillis = frameIdx++ * 100L).completedClip?.let(captured::add)
        }

        assertEquals("Consecutive bursts must coalesce into 1 clip", 1, captured.size)
        assertTrue("Expected mergedEventsCount >= 2, got ${captured.first().mergedEventsCount}", captured.first().mergedEventsCount >= 2)
        assertTrue("Merged clip duration must respect maxMergedClipSeconds", captured.first().durationSeconds <= 60)
    }

    @Test
    fun `yamnet noise classifier discards silence and constant background noise labels`() {
        assertTrue(
            YamnetCategoryMapper.shouldDiscardAsBackgroundNoise(
                YamnetClassificationResult(
                    category = SleepSoundCategory.INDISTINGUISHABLE,
                    yamnetLabel = "White noise",
                    confidence = 0.85f
                )
            )
        )
        assertTrue(
            YamnetCategoryMapper.shouldDiscardAsBackgroundNoise(
                YamnetClassificationResult(
                    category = SleepSoundCategory.EXTERNAL_NOISE,
                    yamnetLabel = "Fan",
                    confidence = 0.72f
                )
            )
        )
        assertTrue(
            YamnetCategoryMapper.shouldDiscardAsBackgroundNoise(
                YamnetClassificationResult(
                    category = SleepSoundCategory.UNIDENTIFIED,
                    yamnetLabel = "Silence",
                    confidence = 0.90f
                )
            )
        )
        assertFalse(
            YamnetCategoryMapper.shouldDiscardAsBackgroundNoise(
                YamnetClassificationResult(
                    category = SleepSoundCategory.HUMAN_VOICE,
                    yamnetLabel = "Speech",
                    confidence = 0.78f
                )
            )
        )
    }

    @Test
    fun `default config disables auto start with lucid night and sets standalone delay to 0`() {
        val cfg = SleepSoundMonitorConfig()
        assertFalse(cfg.autoStartWithLucidNight)
        assertEquals(0, cfg.standaloneStartDelayMinutes)
        assertEquals(20, cfg.minPauseBetweenClipsSeconds)
        assertEquals(12, cfg.maxClipsPerHour)
    }

    @Test
    fun `duplicate and constant noise cleanup planner never deletes starred events`() {
        val base = 1_760_000_000_000L
        val events = listOf(
            SleepSoundEvent(
                id = "starred_noise",
                recordedAtMillis = base,
                durationSeconds = 12,
                category = SleepSoundCategory.INDISTINGUISHABLE,
                yamnetLabel = "White noise",
                confidence = 0.45f,
                audioFilePath = "/tmp/a.wav",
                starred = true,
                fileSizeBytes = 100_000L
            ),
            SleepSoundEvent(
                id = "unstarred_fan",
                recordedAtMillis = base + 60_000L,
                durationSeconds = 12,
                category = SleepSoundCategory.EXTERNAL_NOISE,
                yamnetLabel = "Fan",
                confidence = 0.60f,
                audioFilePath = "/tmp/b.wav",
                starred = false,
                fileSizeBytes = 120_000L
            ),
            SleepSoundEvent(
                id = "voice_1",
                recordedAtMillis = base + 300_000L,
                durationSeconds = 15,
                category = SleepSoundCategory.HUMAN_VOICE,
                yamnetLabel = "Speech",
                confidence = 0.80f,
                audioFilePath = "/tmp/c.wav",
                starred = false,
                fileSizeBytes = 200_000L
            ),
            SleepSoundEvent(
                id = "voice_burst_dup",
                recordedAtMillis = base + 310_000L,
                durationSeconds = 15,
                category = SleepSoundCategory.HUMAN_VOICE,
                yamnetLabel = "Speech",
                confidence = 0.80f,
                audioFilePath = "/tmp/d.wav",
                starred = false,
                fileSizeBytes = 200_000L
            )
        )

        val summary = SleepSoundDuplicateNoisePlanner.analyze(events, duplicateGapMillis = 30_000L)
        assertTrue(summary.candidateIds.contains("unstarred_fan"))
        assertTrue(summary.candidateIds.contains("voice_burst_dup"))
        assertFalse(summary.candidateIds.contains("starred_noise"))
        assertFalse(summary.candidateIds.contains("voice_1"))
        assertEquals(1, summary.constantNoiseCount)
        assertEquals(1, summary.duplicateBurstCount)
    }

    @Test
    fun `standalone monitor screen renders controls settings tonight counter warning and cleanup button`() {
        val state = SoundMonitorUiState(
            config = SleepSoundMonitorConfig(
                standaloneStartDelayMinutes = 0,
                autoStartWithLucidNight = false,
                minPauseBetweenClipsSeconds = 20,
                maxClipsPerHour = 12
            ),
            runtimeState = SleepMonitorRuntimeState(
                isServiceRunning = false,
                clipsThisHour = 12,
                excessiveEventsWarning = true
            ),
            eventsTonightCount = 45,
            isInitialLoading = false
        )

        composeRule.setContent {
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    SoundMonitorScreen(
                        uiState = state,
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

        val list = composeRule.onNodeWithTag("sound_monitor_lazy_column")
        composeRule.onNodeWithTag("sound_start_monitor_button").assertIsDisplayed()
        composeRule.onNodeWithText("Iniciar monitor").assertExists()
        composeRule.onNodeWithTag("sound_tonight_count_tile").assertIsDisplayed()
        composeRule.onNodeWithTag("sound_excessive_events_warning").assertIsDisplayed()

        list.performScrollToNode(hasTestTag("sound_detection_settings_card"))
        composeRule.onNodeWithTag("sound_min_pause_text").assertExists()
        composeRule.onNodeWithTag("sound_max_per_hour_text").assertExists()
        composeRule.onNodeWithTag("sound_auto_start_lucid_switch").assertExists()

        list.performScrollToNode(hasTestTag("sound_clean_noise_duplicates_button"))
        composeRule.onNodeWithTag("sound_clean_noise_duplicates_button").assertIsDisplayed()
    }

    @Test
    fun `microphone coordinator preserves priority when monitor starts independently`() {
        val coordinator = MicrophoneCoordinator(InMemoryMicStateStore())
        val now = 1_700_000_000_000L
        coordinator.onStandaloneMonitorStarted(startDelayMinutes = 0, endAtMillis = now + 3_600_000L, nowMillis = now)
        assertEquals(MicOwner.MONITOR, coordinator.currentState().owner)
        coordinator.onAlarmStarted(now + 1_000L)
        assertEquals(MicOwner.ALARMA, coordinator.currentState().owner)
        coordinator.onStandaloneMonitorStopped()
        assertFalse(coordinator.currentState().standaloneMonitorActive)
    }

    private fun generateSineWave(
        sampleCount: Int,
        amplitude: Double,
        frequencyHz: Double,
        sampleRate: Int = 16_000
    ): ShortArray {
        return ShortArray(sampleCount) { idx ->
            val t = idx.toDouble() / sampleRate.toDouble()
            (amplitude * sin(2.0 * PI * frequencyHz * t)).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }
}
