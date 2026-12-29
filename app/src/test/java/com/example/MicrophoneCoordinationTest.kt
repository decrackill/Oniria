package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.domain.model.SleepMonitorSensitivity
import com.example.sleep.InMemoryMicStateStore
import com.example.sleep.MicOwner
import com.example.sleep.MicrophoneCoordinator
import com.example.sleep.MonitorPauseReason
import com.example.sleep.SharedPrefsMicStateStore
import com.example.sleep.SleepAudioTriggerEngine
import com.example.ui.editor.AudioDictationController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MicrophoneCoordinationTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SharedPrefsMicStateStore(context).clear()
    }

    @Test
    fun `priority enforces ALARMA over GRABACION_MANUAL over MONITOR over IDLE`() {
        val coordinator = MicrophoneCoordinator(InMemoryMicStateStore())
        val now = 1_700_000_000_000L

        assertEquals(MicOwner.IDLE, coordinator.currentState().owner)

        // Start night with monitor -> MONITOR
        coordinator.onNightStarted(
            monitorEnabled = true,
            startDelayMinutes = 0,
            finalDeadlineMillis = now + 4 * 3_600_000L,
            nowMillis = now
        )
        assertEquals(MicOwner.MONITOR, coordinator.currentState().owner)
        assertEquals("Escuchando", coordinator.currentState().notificationStatusLabel(now))

        // Manual recording preempts MONITOR
        assertTrue(coordinator.onManualRecordingStarted(now + 1_000L))
        assertEquals(MicOwner.GRABACION_MANUAL, coordinator.currentState().owner)
        assertEquals("En pausa: grabando", coordinator.currentState().notificationStatusLabel(now + 1_000L))

        // MONITOR cannot preempt GRABACION_MANUAL
        assertFalse(coordinator.requestMonitor(delayMinutes = 0, nowMillis = now + 2_000L))
        assertEquals(MicOwner.GRABACION_MANUAL, coordinator.currentState().owner)

        // ALARMA preempts GRABACION_MANUAL
        coordinator.onAlarmStarted(now + 3_000L)
        assertEquals(MicOwner.ALARMA, coordinator.currentState().owner)
        assertTrue(coordinator.currentState().isAwake)
        assertTrue(coordinator.currentState().manualRecordingSavedByAlarm)
        assertEquals("En pausa: alarma", coordinator.currentState().notificationStatusLabel(now + 3_000L))

        // Neither GRABACION_MANUAL nor MONITOR can preempt ALARMA
        assertFalse(coordinator.onManualRecordingStarted(now + 4_000L))
        assertFalse(coordinator.requestMonitor(delayMinutes = 0, nowMillis = now + 4_000L))
        assertEquals(MicOwner.ALARMA, coordinator.currentState().owner)
    }

    @Test
    fun `alarm during monitor pauses monitor discards active clip and marks night awake`() {
        val coordinator = MicrophoneCoordinator(InMemoryMicStateStore())
        val engine = SleepAudioTriggerEngine(
            sampleRate = 16_000,
            preRollSeconds = 3,
            clipDurationSeconds = 10,
            sensitivity = SleepMonitorSensitivity.HIGH,
            requiredTriggerFrames = 2,
            warmupFrames = 4,
            cooldownFramesAfterClip = 6
        )
        val now = 1_700_000_000_000L
        var discardReason: MonitorPauseReason? = null

        coordinator.addDiscardMonitorListener { reason ->
            discardReason = reason
            engine.discardActiveCapture()
        }

        coordinator.onNightStarted(
            monitorEnabled = true,
            startDelayMinutes = 0,
            finalDeadlineMillis = now + 4 * 3_600_000L,
            nowMillis = now
        )
        assertTrue(coordinator.currentState().isMonitorAllowedToListen)

        // Warm up with quiet frames, then trigger a clip capture with loud frames
        val quiet = generateSineWave(sampleCount = 1_600, amplitude = 80.0, frequencyHz = 120.0)
        repeat(6) { engine.processChunk(quiet, nowMillis = now) }
        val loud = generateSineWave(sampleCount = 1_600, amplitude = 16_000.0, frequencyHz = 440.0)
        engine.processChunk(loud, nowMillis = now + 100L)
        val triggered = engine.processChunk(loud, nowMillis = now + 200L)
        assertTrue("Expected engine to be actively capturing a clip", triggered.isCapturingClip)

        // Alarm rings mid-capture
        coordinator.onAlarmStarted(now + 300L)

        assertEquals(MicOwner.ALARMA, coordinator.currentState().owner)
        assertEquals(MonitorPauseReason.ALARM, discardReason)
        assertTrue(coordinator.currentState().isAwake)
        assertFalse(coordinator.currentState().isMonitorAllowedToListen)
        assertEquals("En pausa: alarma", coordinator.currentState().notificationStatusLabel(now + 300L))
        assertFalse("Active clip must be discarded when alarm starts", engine.isCapturingClip())
        assertEquals(1L, coordinator.currentState().discardCaptureSequence)

        // Continuing to feed audio after discard must not emit the alarm-contaminated clip
        var emittedAfterAlarm = false
        repeat(120) {
            val res = engine.processChunk(quiet, nowMillis = now + 500L + it * 100L)
            if (res.completedClip != null) emittedAfterAlarm = true
        }
        assertFalse("Discarded alarm clip must never be emitted", emittedAfterAlarm)

        // When alarm stops ringing, night stays awake until user acts
        coordinator.onAlarmStopped(now + 10_000L)
        assertTrue(coordinator.currentState().isAwake)
        assertFalse(coordinator.currentState().isMonitorAllowedToListen)
        assertEquals("En pausa: despierto", coordinator.currentState().notificationStatusLabel(now + 10_000L))
    }

    @Test
    fun `manual recording during monitor pauses monitor and restores previous state on finish`() {
        val coordinator = MicrophoneCoordinator(InMemoryMicStateStore())
        val now = 1_700_000_000_000L
        var discardCount = 0
        coordinator.addDiscardMonitorListener { discardCount++ }

        coordinator.onNightStarted(
            monitorEnabled = true,
            startDelayMinutes = 0,
            finalDeadlineMillis = now + 4 * 3_600_000L,
            nowMillis = now
        )
        assertEquals("Escuchando", coordinator.currentState().notificationStatusLabel(now))

        val started = coordinator.onManualRecordingStarted(now + 1_000L)
        assertTrue(started)
        assertEquals(MicOwner.GRABACION_MANUAL, coordinator.currentState().owner)
        assertEquals(MicOwner.MONITOR, coordinator.currentState().previousOwnerBeforeManual)
        assertFalse(coordinator.currentState().isMonitorAllowedToListen)
        assertEquals("En pausa: grabando", coordinator.currentState().notificationStatusLabel(now + 1_000L))
        assertEquals(1, discardCount)

        // Finishing/cancelling manual recording restores MONITOR
        coordinator.onManualRecordingFinished(now + 8_000L)
        assertEquals(MicOwner.MONITOR, coordinator.currentState().owner)
        assertTrue(coordinator.currentState().isMonitorAllowedToListen)
        assertEquals("Escuchando", coordinator.currentState().notificationStatusLabel(now + 8_000L))
    }

    @Test
    fun `alarm during manual recording prioritizes alarm and preserves dictation audio file`() {
        val coordinator = MicrophoneCoordinator(InMemoryMicStateStore())
        val now = 1_700_000_000_000L
        var interruptFired = false
        coordinator.addAlarmInterruptListener { interruptFired = true }

        val controller = AudioDictationController(
            context = context,
            dreamId = "dream_alarm_test",
            onTranscribeAudio = { Result.success("") },
            onCommitText = {},
            microphoneCoordinator = coordinator
        )

        try {
            coordinator.onNightStarted(
                monitorEnabled = true,
                startDelayMinutes = 0,
                finalDeadlineMillis = now + 4 * 3_600_000L,
                nowMillis = now
            )
            assertTrue(coordinator.onManualRecordingStarted(now + 1_000L))

            // Populate temp recording file and flip isRecording to true to verify interrupt handling
            val pendingDir = File(context.filesDir, "pending_dictation").apply { mkdirs() }
            val tempFile = File(pendingDir, "recording_dream_alarm_test.m4a")
            val sampleAudio = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05)
            tempFile.writeBytes(sampleAudio)

            controller.setRecordingActiveForTest(true)

            // Alarm rings while user is recording manually
            coordinator.onAlarmStarted(now + 2_000L)

            assertTrue("Expected alarm interrupt listener to fire", interruptFired)
            assertEquals(MicOwner.ALARMA, coordinator.currentState().owner)
            assertTrue(coordinator.currentState().isAwake)
            assertTrue(coordinator.currentState().manualRecordingSavedByAlarm)

            // Invoking handler preserves the non-empty recording as pending_dictation
            controller.handleAlarmInterrupt()

            assertFalse(controller.isRecording)
            assertTrue("Manual recording must be preserved on alarm", controller.hasPendingAudio)
            val savedFile = controller.pendingAudioFile
            assertNotNull(savedFile)
            assertTrue(savedFile!!.exists())
            assertEquals("pending_dream_alarm_test.m4a", savedFile.name)
            assertEquals(sampleAudio.size.toLong(), savedFile.length())
            assertEquals(
                "Alarma activa: tu grabación se guardó para no perderla.",
                controller.errorMessage
            )

            // Late finish call from UI must NOT steal ownership away from active alarm
            coordinator.onManualRecordingFinished(now + 3_000L)
            assertEquals(MicOwner.ALARMA, coordinator.currentState().owner)
        } finally {
            controller.discardPendingAudio()
            controller.release()
        }
    }

    @Test
    fun `back to sleep resumes monitor after configured latency`() {
        val coordinator = MicrophoneCoordinator(InMemoryMicStateStore())
        val now = 1_700_000_000_000L
        val deadline = now + 5 * 3_600_000L

        coordinator.onNightStarted(
            monitorEnabled = true,
            startDelayMinutes = 0,
            finalDeadlineMillis = deadline,
            nowMillis = now
        )
        coordinator.onAlarmStarted(now + 60_000L)
        assertTrue(coordinator.currentState().isAwake)
        coordinator.onAlarmStopped(now + 90_000L)
        assertTrue(coordinator.currentState().isAwake)

        val resumeTapAt = now + 120_000L
        coordinator.onBackToSleep(
            sleepLatencyMinutes = 15,
            finalDeadlineMillis = deadline,
            monitorEnabled = true,
            nowMillis = resumeTapAt
        )

        val state = coordinator.currentState()
        assertEquals(MicOwner.MONITOR, state.owner)
        assertFalse(state.isAwake)
        assertFalse(state.alarmActive)
        assertEquals(resumeTapAt + 15 * 60_000L, state.monitorResumeAtMillis)
        assertEquals("En espera", state.notificationStatusLabel(resumeTapAt + 5 * 60_000L))
        assertEquals("Escuchando", state.notificationStatusLabel(resumeTapAt + 15 * 60_000L))
        assertTrue(state.isMonitorAllowedToListen)
    }

    @Test
    fun `finish night stops monitor and clears persisted state`() {
        val store = SharedPrefsMicStateStore(context)
        val coordinator = MicrophoneCoordinator(store)
        val now = 1_700_000_000_000L
        var discardCalled = false
        coordinator.addDiscardMonitorListener { discardCalled = true }

        coordinator.onNightStarted(
            monitorEnabled = true,
            startDelayMinutes = 0,
            finalDeadlineMillis = now + 4 * 3_600_000L,
            nowMillis = now
        )
        assertEquals(MicOwner.MONITOR, coordinator.currentState().owner)

        coordinator.onFinishNight()

        assertTrue(discardCalled)
        assertEquals(MicOwner.IDLE, coordinator.currentState().owner)
        assertFalse(coordinator.currentState().nightInProgress)
        assertFalse(coordinator.currentState().monitorEnabledForNight)
        assertFalse(coordinator.currentState().isAwake)

        val reloaded = MicrophoneCoordinator(store)
        assertEquals(MicOwner.IDLE, reloaded.currentState().owner)
        assertFalse(reloaded.currentState().nightInProgress)
    }

    @Test
    fun `ignores clips overlapping with meditation playback or voice guide`() {
        val coordinator = MicrophoneCoordinator(InMemoryMicStateStore())
        val now = 1_700_000_000_000L

        coordinator.onNightStarted(
            monitorEnabled = true,
            startDelayMinutes = 0,
            finalDeadlineMillis = now + 4 * 3_600_000L,
            nowMillis = now
        )

        // Meditation playback
        coordinator.onMeditationPlaybackChanged(true, nowMillis = now + 1_000L)
        assertFalse(coordinator.currentState().isMonitorAllowedToListen)
        assertEquals("En pausa: audio de la app", coordinator.currentState().notificationStatusLabel(now + 1_000L))
        assertTrue(
            coordinator.shouldIgnoreClip(
                clipTriggeredAtMillis = now + 1_500L,
                clipDurationSeconds = 10,
                nowMillis = now + 11_500L
            )
        )

        val meditationEndedAt = now + 20_000L
        coordinator.onMeditationPlaybackChanged(false, nowMillis = meditationEndedAt)
        assertTrue(
            "Clip inside grace tail should be ignored",
            coordinator.shouldIgnoreClip(
                clipTriggeredAtMillis = meditationEndedAt + 1_000L,
                clipDurationSeconds = 10,
                nowMillis = meditationEndedAt + 11_000L
            )
        )
        assertFalse(
            "Clip well after meditation ended should be accepted",
            coordinator.shouldIgnoreClip(
                clipTriggeredAtMillis = meditationEndedAt + 10_000L,
                clipDurationSeconds = 10,
                nowMillis = meditationEndedAt + 20_000L
            )
        )

        // Voice guide speaking
        val voiceStart = meditationEndedAt + 30_000L
        coordinator.onVoiceGuideSpeakingChanged(true, nowMillis = voiceStart)
        assertFalse(coordinator.currentState().isMonitorAllowedToListen)
        assertEquals("En pausa: audio de la app", coordinator.currentState().notificationStatusLabel(voiceStart))
        assertTrue(
            coordinator.shouldIgnoreClip(
                clipTriggeredAtMillis = voiceStart + 500L,
                clipDurationSeconds = 10,
                nowMillis = voiceStart + 10_500L
            )
        )
        coordinator.onVoiceGuideSpeakingChanged(false, nowMillis = voiceStart + 3_000L)
        assertTrue(coordinator.currentState().isMonitorAllowedToListen)
    }

    @Test
    fun `external mic busy and audio focus loss pause and recover without losing night`() {
        val coordinator = MicrophoneCoordinator(InMemoryMicStateStore())
        val now = 1_700_000_000_000L

        coordinator.onNightStarted(
            monitorEnabled = true,
            startDelayMinutes = 0,
            finalDeadlineMillis = now + 4 * 3_600_000L,
            nowMillis = now
        )

        coordinator.onExternalMicBusyChanged(true, nowMillis = now + 1_000L)
        assertFalse(coordinator.currentState().isMonitorAllowedToListen)
        assertEquals(
            "En pausa: otra app usa el micrófono",
            coordinator.currentState().notificationStatusLabel(now + 1_000L)
        )
        coordinator.onExternalMicBusyChanged(false, nowMillis = now + 5_000L)
        assertTrue(coordinator.currentState().isMonitorAllowedToListen)
        assertEquals("Escuchando", coordinator.currentState().notificationStatusLabel(now + 5_000L))

        coordinator.onAudioFocusLostChanged(true, nowMillis = now + 6_000L)
        assertFalse(coordinator.currentState().isMonitorAllowedToListen)
        assertEquals(
            "En pausa: foco de audio",
            coordinator.currentState().notificationStatusLabel(now + 6_000L)
        )
        coordinator.onAudioFocusLostChanged(false, nowMillis = now + 10_000L)
        assertTrue(coordinator.currentState().isMonitorAllowedToListen)
        assertEquals("Escuchando", coordinator.currentState().notificationStatusLabel(now + 10_000L))
        assertTrue(coordinator.currentState().nightInProgress)
    }

    @Test
    fun `disk persistence recovers active night after restart or reboot`() {
        val store = SharedPrefsMicStateStore(context)
        val first = MicrophoneCoordinator(store)
        val now = 1_700_000_000_000L
        val deadline = now + 4 * 3_600_000L

        first.onNightStarted(
            monitorEnabled = true,
            startDelayMinutes = 20,
            finalDeadlineMillis = deadline,
            nowMillis = now
        )

        // Simulate process kill / reboot 8 minutes later
        val afterRestart = MicrophoneCoordinator(SharedPrefsMicStateStore(context))
        val activeDecision = afterRestart.restoreAfterRestart(
            lucidSessionActive = true,
            monitorConfigEnabled = true,
            finalDeadlineMillis = deadline,
            nowMillis = now + 8 * 60_000L
        )
        assertTrue(activeDecision.shouldStartMonitor)
        assertEquals(12, activeDecision.remainingDelayMinutes)
        assertEquals(MicOwner.MONITOR, afterRestart.currentState().owner)

        // If user was already awake when process restarted, do not auto-resume monitor
        afterRestart.onAlarmStarted(now + 30 * 60_000L)
        val afterAwakeRestart = MicrophoneCoordinator(SharedPrefsMicStateStore(context))
        val awakeDecision = afterAwakeRestart.restoreAfterRestart(
            lucidSessionActive = true,
            monitorConfigEnabled = true,
            finalDeadlineMillis = deadline,
            nowMillis = now + 31 * 60_000L
        )
        assertFalse(awakeDecision.shouldStartMonitor)
        assertTrue(afterAwakeRestart.currentState().isAwake)

        // Expired deadline resets to IDLE
        val expiredDecision = afterAwakeRestart.restoreAfterRestart(
            lucidSessionActive = true,
            monitorConfigEnabled = true,
            finalDeadlineMillis = deadline,
            nowMillis = deadline + 1_000L
        )
        assertFalse(expiredDecision.shouldStartMonitor)
        assertEquals(MicOwner.IDLE, afterAwakeRestart.currentState().owner)
        assertFalse(afterAwakeRestart.currentState().nightInProgress)
        assertNull(afterAwakeRestart.currentState().takeIf { it.isAwake })
    }

    @Test
    fun `standalone monitor runs without lucid night and enforces ALARMA over GRABACION_MANUAL over MONITOR`() {
        val coordinator = MicrophoneCoordinator(InMemoryMicStateStore())
        val now = 1_700_000_000_000L

        coordinator.onStandaloneMonitorStarted(
            startDelayMinutes = 0,
            endAtMillis = now + 6 * 3_600_000L,
            nowMillis = now
        )
        assertFalse(coordinator.currentState().nightInProgress)
        assertTrue(coordinator.currentState().standaloneMonitorActive)
        assertEquals(MicOwner.MONITOR, coordinator.currentState().owner)
        assertTrue(coordinator.currentState().isMonitorAllowedToListen)

        // Manual recording preempts standalone monitor, then restores MONITOR
        assertTrue(coordinator.onManualRecordingStarted(now + 1_000L))
        assertEquals(MicOwner.GRABACION_MANUAL, coordinator.currentState().owner)
        assertFalse(coordinator.currentState().isMonitorAllowedToListen)

        coordinator.onManualRecordingFinished(now + 5_000L)
        assertEquals(MicOwner.MONITOR, coordinator.currentState().owner)
        assertTrue(coordinator.currentState().isMonitorAllowedToListen)

        // Alarm preempts standalone monitor
        coordinator.onAlarmStarted(now + 10_000L)
        assertEquals(MicOwner.ALARMA, coordinator.currentState().owner)
        assertFalse(coordinator.currentState().isMonitorAllowedToListen)

        // Finishing Lucid Night does NOT kill an active standalone monitor session
        coordinator.onFinishNight()
        assertTrue(coordinator.currentState().standaloneMonitorActive)

        // Stopping standalone monitor clears everything cleanly
        coordinator.onAlarmStopped(now + 15_000L)
        coordinator.onStandaloneMonitorStopped()
        assertFalse(coordinator.currentState().standaloneMonitorActive)
        assertEquals(MicOwner.IDLE, coordinator.currentState().owner)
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
