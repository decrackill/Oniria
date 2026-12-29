package com.example.meditation

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.OniriaApplication
import com.example.R
import com.example.data.repository.MeditationConfig
import com.example.domain.model.AmbientSoundscape
import com.example.domain.model.BreathingPhaseKind
import com.example.domain.model.MeditationContent
import com.example.domain.model.MeditationMode
import com.example.domain.model.MeditationSessionRecord
import com.example.domain.model.ThirdEyeBackdropMix
import com.example.domain.model.ThirdEyeFrequency
import com.example.sleep.MicrophoneCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

data class MeditationRuntimeState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isCompleted: Boolean = false,
    val mode: MeditationMode = MeditationMode.BREATHING_4_6,
    val soundscape: AmbientSoundscape = AmbientSoundscape.SOFT_RAIN,
    val breathingVibrationEnabled: Boolean = false,
    val voiceGuideEnabled: Boolean = false,
    val voiceGuideVolume: Float = MeditationConfig.DEFAULT_VOICE_GUIDE_VOLUME,
    val voiceGuideMissingSpanish: Boolean = false,
    val thirdEyeFrequency: ThirdEyeFrequency = ThirdEyeFrequency.SILENCE,
    val thirdEyeBackdropMix: ThirdEyeBackdropMix = ThirdEyeBackdropMix.SOFT_RAIN,
    val thirdEyeVolume: Float = MeditationConfig.DEFAULT_THIRD_EYE_VOLUME,
    val durationMinutes: Int = 10,
    val isFreeDuration: Boolean = false,
    val startedAtMillis: Long = 0L,
    val elapsedMillis: Long = 0L,
    val remainingMillis: Long = 0L,
    val totalDurationMillis: Long = 0L,
    val fadeInSeconds: Int = MeditationConfig.DEFAULT_FADE_IN_SECONDS,
    val fadeOutSeconds: Int = MeditationConfig.DEFAULT_FADE_OUT_SECONDS,
    val sleepTimerMinutes: Int = 0
)

class MeditationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var audioEngine: MeditationAudioEngine
    private var voiceGuide: MeditationVoiceGuide? = null
    private var timerJob: Job? = null
    private var completionStopJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var lastAnchorElapsedRealtime = 0L
    private var accumulatedElapsedMillis = 0L
    private var totalDurationMillis = 0L
    private var lastNotifiedSecond = -1L
    private var lastBreathingPhaseIndex = -1
    private var lastVoicePhaseIndex = -1
    private var lastVoiceStepIndex = -1
    private var fadeOutTriggered = false
    private val notificationManager: NotificationManager? by lazy {
        getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    }
    private val cachedVibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioEngine = MeditationAudioEngine(serviceScope)
        ensureChannel(this)
    }

    private fun getOrInitVoiceGuide(): MeditationVoiceGuide {
        voiceGuide?.let { return it }
        return MeditationVoiceGuide(
            context = this,
            scope = serviceScope,
            onDuckingChanged = { ducking ->
                audioEngine.setVoiceDucking(ducking)
                MicrophoneCoordinator.getInstance(applicationContext).onVoiceGuideSpeakingChanged(ducking)
            },
            onAvailabilityChanged = { availability ->
                val missing = availability == SpanishVoiceAvailability.MISSING_SPANISH_VOICE
                _runtimeState.value = _runtimeState.value.copy(voiceGuideMissingSpanish = missing)
            }
        ).also { voiceGuide = it }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val mode = intent.getStringExtra(EXTRA_MODE)?.let {
                    runCatching { MeditationMode.valueOf(it) }.getOrNull()
                } ?: MeditationMode.BREATHING_4_6
                val soundscape = intent.getStringExtra(EXTRA_SOUNDSCAPE)?.let {
                    runCatching { AmbientSoundscape.valueOf(it) }.getOrNull()
                } ?: AmbientSoundscape.SOFT_RAIN
                val rawDuration = intent.getIntExtra(EXTRA_DURATION_MINUTES, 10)
                val durationMinutes = if (rawDuration <= 0) {
                    MeditationContent.FREE_DURATION_MINUTES
                } else {
                    rawDuration.coerceIn(1, 60)
                }
                val thirdEyeFreq = intent.getStringExtra(EXTRA_THIRD_EYE_FREQUENCY)?.let {
                    runCatching { ThirdEyeFrequency.valueOf(it) }.getOrNull()
                } ?: ThirdEyeFrequency.SILENCE
                val thirdEyeMix = intent.getStringExtra(EXTRA_THIRD_EYE_MIX)?.let {
                    runCatching { ThirdEyeBackdropMix.valueOf(it) }.getOrNull()
                } ?: ThirdEyeBackdropMix.SOFT_RAIN
                val thirdEyeVolume = intent.getFloatExtra(
                    EXTRA_THIRD_EYE_VOLUME,
                    MeditationConfig.DEFAULT_THIRD_EYE_VOLUME
                ).coerceIn(0.05f, 0.75f)
                val breathingVibration = intent.getBooleanExtra(EXTRA_BREATHING_VIBRATION, false)
                val voiceGuideEnabled = intent.getBooleanExtra(EXTRA_VOICE_GUIDE_ENABLED, false)
                val voiceGuideVolume = intent.getFloatExtra(
                    EXTRA_VOICE_GUIDE_VOLUME,
                    MeditationConfig.DEFAULT_VOICE_GUIDE_VOLUME
                ).coerceIn(0.10f, 1.0f)
                val fadeInSeconds = intent.getIntExtra(
                    EXTRA_FADE_IN_SECONDS,
                    MeditationConfig.DEFAULT_FADE_IN_SECONDS
                ).coerceIn(1, 10)
                val fadeOutSeconds = intent.getIntExtra(
                    EXTRA_FADE_OUT_SECONDS,
                    MeditationConfig.DEFAULT_FADE_OUT_SECONDS
                ).coerceIn(1, 15)
                val sleepTimerMinutes = intent.getIntExtra(EXTRA_SLEEP_TIMER_MINUTES, 0)
                    .coerceIn(0, 120)
                startSession(
                    mode = mode,
                    soundscape = soundscape,
                    durationMinutes = durationMinutes,
                    breathingVibrationEnabled = breathingVibration,
                    voiceGuideEnabled = voiceGuideEnabled,
                    voiceGuideVolume = voiceGuideVolume,
                    thirdEyeFrequency = thirdEyeFreq,
                    thirdEyeBackdropMix = thirdEyeMix,
                    thirdEyeVolume = thirdEyeVolume,
                    fadeInSeconds = fadeInSeconds,
                    fadeOutSeconds = fadeOutSeconds,
                    sleepTimerMinutes = sleepTimerMinutes
                )
            }
            ACTION_PAUSE -> pauseSession()
            ACTION_RESUME -> resumeSession()
            ACTION_TOGGLE_PAUSE -> {
                if (_runtimeState.value.isPaused) resumeSession() else pauseSession()
            }
            ACTION_UPDATE_SOUNDSCAPE -> {
                val soundscape = intent.getStringExtra(EXTRA_SOUNDSCAPE)?.let {
                    runCatching { AmbientSoundscape.valueOf(it) }.getOrNull()
                } ?: return START_NOT_STICKY
                updateSoundscape(soundscape)
            }
            ACTION_UPDATE_BREATHING_VIBRATION -> {
                val enabled = intent.getBooleanExtra(EXTRA_BREATHING_VIBRATION, false)
                val current = _runtimeState.value
                if (current.isRunning) {
                    _runtimeState.value = current.copy(breathingVibrationEnabled = enabled)
                }
            }
            ACTION_UPDATE_VOICE_GUIDE -> {
                val current = _runtimeState.value
                val enabled = intent.getBooleanExtra(EXTRA_VOICE_GUIDE_ENABLED, current.voiceGuideEnabled)
                val volume = intent.getFloatExtra(EXTRA_VOICE_GUIDE_VOLUME, current.voiceGuideVolume)
                    .coerceIn(0.10f, 1.0f)
                updateVoiceGuide(enabled, volume)
            }
            ACTION_UPDATE_THIRD_EYE_AUDIO -> {
                val freq = intent.getStringExtra(EXTRA_THIRD_EYE_FREQUENCY)?.let {
                    runCatching { ThirdEyeFrequency.valueOf(it) }.getOrNull()
                } ?: _runtimeState.value.thirdEyeFrequency
                val mix = intent.getStringExtra(EXTRA_THIRD_EYE_MIX)?.let {
                    runCatching { ThirdEyeBackdropMix.valueOf(it) }.getOrNull()
                } ?: _runtimeState.value.thirdEyeBackdropMix
                updateThirdEyeAudio(freq, mix)
            }
            ACTION_UPDATE_THIRD_EYE_VOLUME -> {
                val volume = intent.getFloatExtra(
                    EXTRA_THIRD_EYE_VOLUME,
                    _runtimeState.value.thirdEyeVolume
                ).coerceIn(0.05f, 0.75f)
                updateThirdEyeVolume(volume)
            }
            ACTION_UPDATE_MIX_SETTINGS -> {
                val current = _runtimeState.value
                if (current.isRunning) {
                    val fadeIn = intent.getIntExtra(EXTRA_FADE_IN_SECONDS, current.fadeInSeconds).coerceIn(1, 10)
                    val fadeOut = intent.getIntExtra(EXTRA_FADE_OUT_SECONDS, current.fadeOutSeconds).coerceIn(1, 15)
                    val sleepMin = intent.getIntExtra(EXTRA_SLEEP_TIMER_MINUTES, current.sleepTimerMinutes).coerceIn(0, 120)
                    _runtimeState.value = current.copy(
                        fadeInSeconds = fadeIn,
                        fadeOutSeconds = fadeOut,
                        sleepTimerMinutes = sleepMin
                    )
                }
            }
            ACTION_STOP -> stopSessionEarly()
            ACTION_DISMISS_COMPLETED -> {
                _runtimeState.value = _runtimeState.value.copy(isCompleted = false)
            }
        }
        return START_NOT_STICKY
    }

    private fun startSession(
        mode: MeditationMode,
        soundscape: AmbientSoundscape,
        durationMinutes: Int,
        breathingVibrationEnabled: Boolean,
        voiceGuideEnabled: Boolean,
        voiceGuideVolume: Float,
        thirdEyeFrequency: ThirdEyeFrequency,
        thirdEyeBackdropMix: ThirdEyeBackdropMix,
        thirdEyeVolume: Float,
        fadeInSeconds: Int = MeditationConfig.DEFAULT_FADE_IN_SECONDS,
        fadeOutSeconds: Int = MeditationConfig.DEFAULT_FADE_OUT_SECONDS,
        sleepTimerMinutes: Int = 0
    ) {
        completionStopJob?.cancel()
        timerJob?.cancel()

        val isFreeMode = durationMinutes == MeditationContent.FREE_DURATION_MINUTES
        val totalMs = if (isFreeMode) 0L else durationMinutes * 60_000L
        totalDurationMillis = totalMs
        accumulatedElapsedMillis = 0L
        lastAnchorElapsedRealtime = SystemClock.elapsedRealtime()
        lastNotifiedSecond = -1L
        lastBreathingPhaseIndex = if (mode.isBreathingMode) 0 else -1
        lastVoicePhaseIndex = -1
        lastVoiceStepIndex = -1
        fadeOutTriggered = false

        if (voiceGuideEnabled) {
            getOrInitVoiceGuide().setVolume(voiceGuideVolume)
        } else {
            voiceGuide?.stopSpeaking()
        }

        val initialState = MeditationRuntimeState(
            isRunning = true,
            isPaused = false,
            isCompleted = false,
            mode = mode,
            soundscape = soundscape,
            breathingVibrationEnabled = breathingVibrationEnabled,
            voiceGuideEnabled = voiceGuideEnabled,
            voiceGuideVolume = voiceGuideVolume,
            voiceGuideMissingSpanish = _runtimeState.value.voiceGuideMissingSpanish,
            thirdEyeFrequency = thirdEyeFrequency,
            thirdEyeBackdropMix = thirdEyeBackdropMix,
            thirdEyeVolume = thirdEyeVolume,
            durationMinutes = durationMinutes,
            isFreeDuration = isFreeMode,
            startedAtMillis = System.currentTimeMillis(),
            elapsedMillis = 0L,
            remainingMillis = totalMs,
            totalDurationMillis = totalMs,
            fadeInSeconds = fadeInSeconds,
            fadeOutSeconds = fadeOutSeconds,
            sleepTimerMinutes = sleepTimerMinutes
        )
        _runtimeState.value = initialState

        val wakeLockMs = if (isFreeMode) 4 * 60 * 60_000L else totalMs + 60_000L
        acquireWakeLock(wakeLockMs)
        promoteForeground(initialState)

        MicrophoneCoordinator.getInstance(applicationContext).onMeditationPlaybackChanged(true)
        audioEngine.startThirdEyeAudio(
            frequency = thirdEyeFrequency,
            backdropMix = thirdEyeBackdropMix,
            volume = thirdEyeVolume,
            fadeInMs = fadeInSeconds.toLong() * 1_000L
        )
        audioEngine.playBell()

        startTickerLoop()
    }

    private fun pauseSession() {
        val current = _runtimeState.value
        if (!current.isRunning || current.isPaused) return

        val now = SystemClock.elapsedRealtime()
        val rawElapsed = accumulatedElapsedMillis + (now - lastAnchorElapsedRealtime)
        accumulatedElapsedMillis = if (current.isFreeDuration) {
            rawElapsed.coerceAtLeast(0L)
        } else {
            rawElapsed.coerceAtMost(totalDurationMillis)
        }
        timerJob?.cancel()
        voiceGuide?.stopSpeaking()
        audioEngine.pauseAmbient()
        MicrophoneCoordinator.getInstance(applicationContext).apply {
            onVoiceGuideSpeakingChanged(false)
            onMeditationPlaybackChanged(false)
        }
        releaseWakeLock()

        val updated = current.copy(
            isPaused = true,
            elapsedMillis = accumulatedElapsedMillis,
            remainingMillis = if (current.isFreeDuration) {
                0L
            } else {
                (totalDurationMillis - accumulatedElapsedMillis).coerceAtLeast(0L)
            }
        )
        _runtimeState.value = updated
        updateNotification(updated)
    }

    private fun resumeSession() {
        val current = _runtimeState.value
        if (!current.isRunning || !current.isPaused) return

        lastAnchorElapsedRealtime = SystemClock.elapsedRealtime()
        val wakeLockMs = if (current.isFreeDuration) {
            4 * 60 * 60_000L
        } else {
            (totalDurationMillis - accumulatedElapsedMillis).coerceAtLeast(0L) + 60_000L
        }
        acquireWakeLock(wakeLockMs)
        MicrophoneCoordinator.getInstance(applicationContext).onMeditationPlaybackChanged(true)
        audioEngine.resumeAmbient()

        val updated = current.copy(isPaused = false)
        _runtimeState.value = updated
        updateNotification(updated)
        startTickerLoop()
    }

    private fun updateSoundscape(soundscape: AmbientSoundscape) {
        val current = _runtimeState.value
        if (!current.isRunning) return
        _runtimeState.value = current.copy(soundscape = soundscape)
        audioEngine.startAmbient(soundscape = soundscape, volume = 0.42f, fadeInMs = 1_500L)
        if (current.isPaused) {
            audioEngine.pauseAmbient()
        }
    }

    private fun updateThirdEyeAudio(
        frequency: ThirdEyeFrequency,
        backdropMix: ThirdEyeBackdropMix
    ) {
        val current = _runtimeState.value
        if (!current.isRunning) return
        val updated = current.copy(
            thirdEyeFrequency = frequency,
            thirdEyeBackdropMix = backdropMix
        )
        _runtimeState.value = updated
        audioEngine.startThirdEyeAudio(
            frequency = frequency,
            backdropMix = backdropMix,
            volume = updated.thirdEyeVolume,
            fadeInMs = 1_500L
        )
        if (current.isPaused) {
            audioEngine.pauseAmbient()
        }
        updateNotification(updated)
    }

    private fun updateVoiceGuide(enabled: Boolean, volume: Float) {
        val current = _runtimeState.value
        if (!current.isRunning) return
        val wasEnabled = current.voiceGuideEnabled
        _runtimeState.value = current.copy(
            voiceGuideEnabled = enabled,
            voiceGuideVolume = volume
        )
        if (!enabled) {
            voiceGuide?.stopSpeaking()
        } else {
            getOrInitVoiceGuide().setVolume(volume)
            if (!wasEnabled) {
                lastVoicePhaseIndex = -1
                lastVoiceStepIndex = -1
            }
        }
    }

    private fun updateThirdEyeVolume(volume: Float) {
        val current = _runtimeState.value
        if (!current.isRunning) return
        _runtimeState.value = current.copy(thirdEyeVolume = volume)
        audioEngine.setLiveVolume(volume)
    }

    private fun startTickerLoop() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (isActive) {
                val now = SystemClock.elapsedRealtime()
                val current = _runtimeState.value
                val rawElapsed = accumulatedElapsedMillis + (now - lastAnchorElapsedRealtime)
                val elapsed = if (current.isFreeDuration) {
                    rawElapsed.coerceAtLeast(0L)
                } else {
                    rawElapsed.coerceAtMost(totalDurationMillis)
                }
                val remaining = if (current.isFreeDuration) {
                    0L
                } else {
                    (totalDurationMillis - elapsed).coerceAtLeast(0L)
                }

                val updated = current.copy(
                    elapsedMillis = elapsed,
                    remainingMillis = remaining
                )
                _runtimeState.value = updated

                // Breathing phase haptics + optional Spanish TTS phase cues ("Inhala", "Mantén", "Exhala")
                if (updated.mode.isBreathingMode) {
                    val snapshot = MeditationContent.breathingSnapshotAt(updated.mode, elapsed)
                    if (snapshot.phaseIndex != lastBreathingPhaseIndex) {
                        lastBreathingPhaseIndex = snapshot.phaseIndex
                        if (updated.breathingVibrationEnabled && (updated.isFreeDuration || remaining > 0L)) {
                            triggerGentlePhaseVibration(snapshot.phase.kind)
                        }
                    }
                    if (updated.voiceGuideEnabled &&
                        snapshot.phaseIndex != lastVoicePhaseIndex &&
                        (updated.isFreeDuration || remaining > 1_200L)
                    ) {
                        lastVoicePhaseIndex = snapshot.phaseIndex
                        getOrInitVoiceGuide().apply {
                            setVolume(updated.voiceGuideVolume)
                            speakCue(
                                text = MeditationContent.breathingVoiceCue(snapshot.phase.kind),
                                speechRate = 1.0f
                            )
                        }
                    }
                } else if (updated.voiceGuideEnabled && (updated.isFreeDuration || remaining > 2_000L)) {
                    val steps = MeditationContent.stepsFor(updated.mode)
                    if (steps.isNotEmpty()) {
                        val stepIndex = MeditationContent.stepIndexAt(
                            mode = updated.mode,
                            elapsedMillis = elapsed,
                            totalDurationMillis = totalDurationMillis
                        )
                        if (stepIndex != lastVoiceStepIndex) {
                            lastVoiceStepIndex = stepIndex
                            val step = steps[stepIndex]
                            getOrInitVoiceGuide().apply {
                                setVolume(updated.voiceGuideVolume)
                                speakCue(
                                    text = MeditationContent.guidedStepVoiceText(step),
                                    speechRate = 0.94f
                                )
                            }
                        }
                    }
                }

                if (updated.isFreeDuration) {
                    val sleepMs = updated.sleepTimerMinutes.toLong() * 60_000L
                    val fadeOutMs = updated.fadeOutSeconds.toLong() * 1_000L
                    if (sleepMs > 0L) {
                        val remSleep = (sleepMs - elapsed).coerceAtLeast(0L)
                        if (remSleep in 1L..(fadeOutMs + 300L) && !fadeOutTriggered) {
                            fadeOutTriggered = true
                            audioEngine.fadeOutAmbient(durationMs = (remSleep - 200L).coerceIn(800L, fadeOutMs))
                        }
                        if (elapsed >= sleepMs) {
                            completeSession(updated)
                            break
                        }
                    }
                    val elapsedSec = elapsed / 1000L
                    if (lastNotifiedSecond == -1L || elapsedSec / 10L != lastNotifiedSecond / 10L) {
                        lastNotifiedSecond = elapsedSec
                        updateNotification(updated)
                    }
                } else {
                    val fadeOutMs = updated.fadeOutSeconds.toLong() * 1_000L
                    if (remaining in 1L..(fadeOutMs + 300L) && !fadeOutTriggered) {
                        fadeOutTriggered = true
                        audioEngine.fadeOutAmbient(durationMs = (remaining - 200L).coerceIn(800L, fadeOutMs))
                    }

                    val remainingSec = remaining / 1000L
                    if (lastNotifiedSecond == -1L || remainingSec / 10L != lastNotifiedSecond / 10L) {
                        lastNotifiedSecond = remainingSec
                        updateNotification(updated)
                    }

                    if (remaining <= 0L) {
                        completeSession(updated)
                        break
                    }
                }
                delay(if (updated.mode.isBreathingMode) 100L else 250L)
            }
        }
    }

    private fun triggerGentlePhaseVibration(kind: BreathingPhaseKind) {
        val durationMs = when (kind) {
            BreathingPhaseKind.INHALE -> 52L
            BreathingPhaseKind.EXHALE -> 40L
            BreathingPhaseKind.HOLD_FULL, BreathingPhaseKind.HOLD_EMPTY -> 28L
        }
        val amplitude = when (kind) {
            BreathingPhaseKind.INHALE -> 85
            BreathingPhaseKind.EXHALE -> 65
            BreathingPhaseKind.HOLD_FULL, BreathingPhaseKind.HOLD_EMPTY -> 48
        }
        runCatching {
            val vibrator = cachedVibrator ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
        }
    }

    private fun recordSoundscapeFor(state: MeditationRuntimeState): AmbientSoundscape {
        return when (state.thirdEyeBackdropMix) {
            ThirdEyeBackdropMix.SOFT_RAIN -> AmbientSoundscape.SOFT_RAIN
            ThirdEyeBackdropMix.NIGHT_WAVES -> AmbientSoundscape.NIGHT_WAVES
            ThirdEyeBackdropMix.NONE -> when (state.thirdEyeFrequency) {
                ThirdEyeFrequency.HARMONIC_BOWL,
                ThirdEyeFrequency.CRYSTAL_BOWL,
                ThirdEyeFrequency.TIBETAN_BOWLS,
                ThirdEyeFrequency.SOFT_GONG,
                ThirdEyeFrequency.OM_DRONE -> AmbientSoundscape.LUNAR_HUM
                else -> AmbientSoundscape.SILENCE
            }
        }
    }

    private suspend fun persistAndAutoSync(record: MeditationSessionRecord) {
        val container = (application as OniriaApplication).container
        container.meditationRepository.recordSession(record)
        val settings = container.settingsRepository.settingsFlow.first()
        if (settings.autoSyncEnabled && (settings.apiBaseUrl.isNotBlank() || settings.altApiBaseUrl.isNotBlank())) {
            container.meditationRepository.syncWithRemote(
                primaryUrl = settings.apiBaseUrl,
                altUrl = settings.altApiBaseUrl,
                token = settings.apiToken
            )
        }
    }

    private fun completeSession(finalState: MeditationRuntimeState) {
        timerJob?.cancel()
        voiceGuide?.stopSpeaking()
        audioEngine.stopAmbient()
        audioEngine.playBell()
        MicrophoneCoordinator.getInstance(applicationContext).apply {
            onVoiceGuideSpeakingChanged(false)
            onMeditationPlaybackChanged(false)
        }
        releaseWakeLock()

        val completedAt = System.currentTimeMillis()
        val record = MeditationSessionRecord(
            mode = finalState.mode,
            soundscape = recordSoundscapeFor(finalState),
            durationMinutes = finalState.durationMinutes,
            completedSeconds = (totalDurationMillis / 1000L).toInt(),
            startedAtMillis = finalState.startedAtMillis,
            completedAtMillis = completedAt,
            updatedAtMillis = completedAt
        )

        _runtimeState.value = finalState.copy(
            isRunning = false,
            isPaused = false,
            isCompleted = true,
            elapsedMillis = totalDurationMillis,
            remainingMillis = 0L
        )

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        manager?.notify(COMPLETION_NOTIFICATION_ID, buildCompletionNotification(finalState.mode))

        completionStopJob = serviceScope.launch {
            persistAndAutoSync(record)
            delay(4_000L)
            ServiceCompat.stopForeground(this@MeditationService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun stopSessionEarly() {
        val current = _runtimeState.value
        timerJob?.cancel()
        completionStopJob?.cancel()
        voiceGuide?.stopSpeaking()

        val rawElapsed = if (current.isRunning && !current.isPaused) {
            accumulatedElapsedMillis + (SystemClock.elapsedRealtime() - lastAnchorElapsedRealtime)
        } else {
            current.elapsedMillis
        }
        val elapsed = if (current.isFreeDuration) {
            rawElapsed.coerceAtLeast(0L)
        } else {
            rawElapsed.coerceAtMost(totalDurationMillis)
        }

        val elapsedSeconds = (elapsed / 1000L).toInt()
        val shouldRecord = current.isRunning && if (current.isFreeDuration) {
            elapsedSeconds >= 1
        } else {
            elapsedSeconds >= 60
        }

        audioEngine.releaseAll()
        MicrophoneCoordinator.getInstance(applicationContext).apply {
            onVoiceGuideSpeakingChanged(false)
            onMeditationPlaybackChanged(false)
        }
        releaseWakeLock()
        _runtimeState.value = current.copy(
            isRunning = false,
            isPaused = false,
            isCompleted = current.isFreeDuration && shouldRecord,
            elapsedMillis = 0L,
            remainingMillis = 0L
        )
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)

        if (shouldRecord) {
            val completedAt = System.currentTimeMillis()
            val record = MeditationSessionRecord(
                mode = current.mode,
                soundscape = recordSoundscapeFor(current),
                durationMinutes = current.durationMinutes,
                completedSeconds = elapsedSeconds,
                startedAtMillis = current.startedAtMillis,
                completedAtMillis = completedAt,
                updatedAtMillis = completedAt
            )
            completionStopJob = serviceScope.launch {
                persistAndAutoSync(record)
                stopSelf()
            }
        } else {
            stopSelf()
        }
    }

    private fun promoteForeground(state: MeditationRuntimeState) {
        val notification = buildActiveNotification(state)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
    }

    private fun updateNotification(state: MeditationRuntimeState) {
        notificationManager?.notify(NOTIFICATION_ID, buildActiveNotification(state))
    }

    private fun buildActiveNotification(state: MeditationRuntimeState): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_MEDITATION, true)
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            6101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, MeditationService::class.java).apply {
            action = ACTION_TOGGLE_PAUSE
        }
        val togglePendingIntent = PendingIntent.getService(
            this,
            6102,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, MeditationService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            6103,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val subtitleLabel = when {
            state.thirdEyeFrequency == ThirdEyeFrequency.SILENCE &&
                state.thirdEyeBackdropMix == ThirdEyeBackdropMix.NONE -> "Solo campana"
            state.thirdEyeFrequency == ThirdEyeFrequency.SILENCE ->
                state.thirdEyeBackdropMix.labelEs
            state.thirdEyeBackdropMix == ThirdEyeBackdropMix.NONE ->
                state.thirdEyeFrequency.shortChipEs
            else ->
                "${state.thirdEyeFrequency.shortChipEs} + ${state.thirdEyeBackdropMix.labelEs}"
        }
        val statusText = if (state.isFreeDuration) {
            val elapsedSec = (state.elapsedMillis / 1000L).coerceAtLeast(0L)
            val timerText = String.format(Locale.getDefault(), "%02d:%02d", elapsedSec / 60L, elapsedSec % 60L)
            if (state.isPaused) "En pausa · $timerText" else "Libre · $timerText · $subtitleLabel"
        } else {
            val totalSec = ((state.remainingMillis + 999L) / 1000L).coerceAtLeast(0L)
            val timerText = String.format(Locale.getDefault(), "%02d:%02d", totalSec / 60L, totalSec % 60L)
            if (state.isPaused) "En pausa · $timerText" else "Restante $timerText · $subtitleLabel"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("${state.mode.titleEs} · Oniria")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openPendingIntent)
            .addAction(
                R.mipmap.ic_launcher,
                if (state.isPaused) "Reanudar" else "Pausar",
                togglePendingIntent
            )
            .addAction(
                R.mipmap.ic_launcher,
                "Finalizar",
                stopPendingIntent
            )
            .build()
    }

    private fun buildCompletionNotification(mode: MeditationMode): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_MEDITATION, true)
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            6104,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Meditación completada")
            .setContentText("${mode.titleEs} finalizada. Descansa tranquilo.")
            .setAutoCancel(true)
            .setSilent(true)
            .setContentIntent(openPendingIntent)
            .build()
    }

    private fun acquireWakeLock(timeoutMs: Long) {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "oniria:MeditationServiceWakeLock"
        ).apply {
            setReferenceCounted(false)
            acquire(timeoutMs.coerceAtLeast(60_000L))
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    override fun onDestroy() {
        timerJob?.cancel()
        completionStopJob?.cancel()
        voiceGuide?.release()
        voiceGuide = null
        audioEngine.releaseAll()
        MicrophoneCoordinator.getInstance(applicationContext).apply {
            onVoiceGuideSpeakingChanged(false)
            onMeditationPlaybackChanged(false)
        }
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "oniria_meditation_v1"
        const val NOTIFICATION_ID = 7801
        const val COMPLETION_NOTIFICATION_ID = 7802
        const val EXTRA_OPEN_MEDITATION = "extra_open_meditation"

        const val ACTION_START = "com.example.action.START_MEDITATION"
        const val ACTION_PAUSE = "com.example.action.PAUSE_MEDITATION"
        const val ACTION_RESUME = "com.example.action.RESUME_MEDITATION"
        const val ACTION_TOGGLE_PAUSE = "com.example.action.TOGGLE_PAUSE_MEDITATION"
        const val ACTION_STOP = "com.example.action.STOP_MEDITATION"
        const val ACTION_UPDATE_SOUNDSCAPE = "com.example.action.UPDATE_MEDITATION_SOUNDSCAPE"
        const val ACTION_UPDATE_BREATHING_VIBRATION = "com.example.action.UPDATE_BREATHING_VIBRATION"
        const val ACTION_UPDATE_VOICE_GUIDE = "com.example.action.UPDATE_VOICE_GUIDE"
        const val ACTION_UPDATE_THIRD_EYE_AUDIO = "com.example.action.UPDATE_THIRD_EYE_AUDIO"
        const val ACTION_UPDATE_THIRD_EYE_VOLUME = "com.example.action.UPDATE_THIRD_EYE_VOLUME"
        const val ACTION_UPDATE_MIX_SETTINGS = "com.example.action.UPDATE_MEDITATION_MIX_SETTINGS"
        const val ACTION_DISMISS_COMPLETED = "com.example.action.DISMISS_MEDITATION_COMPLETED"

        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_SOUNDSCAPE = "extra_soundscape"
        const val EXTRA_BREATHING_VIBRATION = "extra_breathing_vibration"
        const val EXTRA_VOICE_GUIDE_ENABLED = "extra_voice_guide_enabled"
        const val EXTRA_VOICE_GUIDE_VOLUME = "extra_voice_guide_volume"
        const val EXTRA_DURATION_MINUTES = "extra_duration_minutes"
        const val EXTRA_THIRD_EYE_FREQUENCY = "extra_third_eye_frequency"
        const val EXTRA_THIRD_EYE_MIX = "extra_third_eye_mix"
        const val EXTRA_THIRD_EYE_VOLUME = "extra_third_eye_volume"
        const val EXTRA_FADE_IN_SECONDS = "extra_fade_in_seconds"
        const val EXTRA_FADE_OUT_SECONDS = "extra_fade_out_seconds"
        const val EXTRA_SLEEP_TIMER_MINUTES = "extra_sleep_timer_minutes"

        private val _runtimeState = MutableStateFlow(MeditationRuntimeState())
        val runtimeState: StateFlow<MeditationRuntimeState> = _runtimeState.asStateFlow()

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return

            val channel = NotificationChannel(
                CHANNEL_ID,
                "Sesiones de meditación",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Temporizador y sonidos suaves mientras meditas con la pantalla apagada."
                setSound(null, null)
                enableVibration(false)
            }
            manager.createNotificationChannel(channel)
        }

        fun start(
            context: Context,
            mode: MeditationMode,
            soundscape: AmbientSoundscape,
            durationMinutes: Int,
            breathingVibrationEnabled: Boolean = false,
            voiceGuideEnabled: Boolean = false,
            voiceGuideVolume: Float = MeditationConfig.DEFAULT_VOICE_GUIDE_VOLUME,
            thirdEyeFrequency: ThirdEyeFrequency = ThirdEyeFrequency.SILENCE,
            thirdEyeBackdropMix: ThirdEyeBackdropMix = ThirdEyeBackdropMix.SOFT_RAIN,
            thirdEyeVolume: Float = MeditationConfig.DEFAULT_THIRD_EYE_VOLUME,
            fadeInSeconds: Int = MeditationConfig.DEFAULT_FADE_IN_SECONDS,
            fadeOutSeconds: Int = MeditationConfig.DEFAULT_FADE_OUT_SECONDS,
            sleepTimerMinutes: Int = 0
        ) {
            val intent = Intent(context, MeditationService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MODE, mode.name)
                putExtra(EXTRA_SOUNDSCAPE, soundscape.name)
                putExtra(EXTRA_DURATION_MINUTES, durationMinutes)
                putExtra(EXTRA_BREATHING_VIBRATION, breathingVibrationEnabled)
                putExtra(EXTRA_VOICE_GUIDE_ENABLED, voiceGuideEnabled)
                putExtra(EXTRA_VOICE_GUIDE_VOLUME, voiceGuideVolume)
                putExtra(EXTRA_THIRD_EYE_FREQUENCY, thirdEyeFrequency.name)
                putExtra(EXTRA_THIRD_EYE_MIX, thirdEyeBackdropMix.name)
                putExtra(EXTRA_THIRD_EYE_VOLUME, thirdEyeVolume)
                putExtra(EXTRA_FADE_IN_SECONDS, fadeInSeconds)
                putExtra(EXTRA_FADE_OUT_SECONDS, fadeOutSeconds)
                putExtra(EXTRA_SLEEP_TIMER_MINUTES, sleepTimerMinutes)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun togglePause(context: Context) {
            val intent = Intent(context, MeditationService::class.java).apply {
                action = ACTION_TOGGLE_PAUSE
            }
            runCatching { context.startService(intent) }
        }

        fun updateSoundscape(context: Context, soundscape: AmbientSoundscape) {
            val intent = Intent(context, MeditationService::class.java).apply {
                action = ACTION_UPDATE_SOUNDSCAPE
                putExtra(EXTRA_SOUNDSCAPE, soundscape.name)
            }
            runCatching { context.startService(intent) }
        }

        fun updateBreathingVibration(context: Context, enabled: Boolean) {
            val intent = Intent(context, MeditationService::class.java).apply {
                action = ACTION_UPDATE_BREATHING_VIBRATION
                putExtra(EXTRA_BREATHING_VIBRATION, enabled)
            }
            runCatching { context.startService(intent) }
        }

        fun updateVoiceGuide(context: Context, enabled: Boolean, volume: Float) {
            val intent = Intent(context, MeditationService::class.java).apply {
                action = ACTION_UPDATE_VOICE_GUIDE
                putExtra(EXTRA_VOICE_GUIDE_ENABLED, enabled)
                putExtra(EXTRA_VOICE_GUIDE_VOLUME, volume)
            }
            runCatching { context.startService(intent) }
        }

        fun updateThirdEyeAudio(
            context: Context,
            frequency: ThirdEyeFrequency,
            backdropMix: ThirdEyeBackdropMix
        ) {
            val intent = Intent(context, MeditationService::class.java).apply {
                action = ACTION_UPDATE_THIRD_EYE_AUDIO
                putExtra(EXTRA_THIRD_EYE_FREQUENCY, frequency.name)
                putExtra(EXTRA_THIRD_EYE_MIX, backdropMix.name)
            }
            runCatching { context.startService(intent) }
        }

        fun updateThirdEyeVolume(context: Context, volume: Float) {
            val intent = Intent(context, MeditationService::class.java).apply {
                action = ACTION_UPDATE_THIRD_EYE_VOLUME
                putExtra(EXTRA_THIRD_EYE_VOLUME, volume)
            }
            runCatching { context.startService(intent) }
        }

        fun updateMixSettings(
            context: Context,
            fadeInSeconds: Int,
            fadeOutSeconds: Int,
            sleepTimerMinutes: Int
        ) {
            val intent = Intent(context, MeditationService::class.java).apply {
                action = ACTION_UPDATE_MIX_SETTINGS
                putExtra(EXTRA_FADE_IN_SECONDS, fadeInSeconds)
                putExtra(EXTRA_FADE_OUT_SECONDS, fadeOutSeconds)
                putExtra(EXTRA_SLEEP_TIMER_MINUTES, sleepTimerMinutes)
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, MeditationService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        fun clearCompletedBanner() {
            _runtimeState.value = _runtimeState.value.copy(isCompleted = false)
        }
    }
}
