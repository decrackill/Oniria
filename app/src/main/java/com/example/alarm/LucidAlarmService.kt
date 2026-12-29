package com.example.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.ServiceCompat
import com.example.OniriaApplication
import com.example.sleep.MicrophoneCoordinator
import com.example.sleep.SleepSoundMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LucidAlarmService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var audioPrepareJob: Job? = null
    private var volumeRampJob: Job? = null
    private var autoSilenceJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var isPlaying = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_RINGING -> {
                stopAlarmAndSelf()
                return START_NOT_STICKY
            }
            ACTION_FINISH_NIGHT -> {
                serviceScope.launch {
                    val container = (application as OniriaApplication).container
                    val session = container.lucidNightRepository.getSession()
                    if (session.isActive) {
                        container.realityCheckRepository.recordMorningEntry(
                            com.example.domain.model.LucidMorningRecord(
                                nightStartMillis = session.bedTimeMillis,
                                recordedAtMillis = System.currentTimeMillis(),
                                wakeupCount = session.currentWakeupIndex,
                                summary = "Noche lúcida finalizada desde notificación"
                            )
                        )
                    }
                    container.lucidAlarmScheduler.cancelScheduledAlarm()
                    container.lucidNightRepository.clearSession()
                    container.microphoneCoordinator.onFinishNight()
                    container.sleepSoundRepository.markWakeupReviewWindowIfNeeded(System.currentTimeMillis())
                    SleepSoundMonitorService.stopMonitor(this@LucidAlarmService)
                    stopAlarmAndSelf()
                }
                return START_NOT_STICKY
            }
            else -> {
                startForegroundAndAlarm()
                return START_NOT_STICKY
            }
        }
    }

    private fun startForegroundAndAlarm() {
        acquireServiceWakeLock()

        val container = (application as OniriaApplication).container
        // Immediately elevate priority to ALARMA so monitor discards any active clip and
        // any manual dictation saves its recording without losing audio.
        container.microphoneCoordinator.onAlarmStarted()

        serviceScope.launch {
            container.lucidNightRepository.markAlarmRung()
            val session = container.lucidNightRepository.getSession()
            if (session.isFinalAlarm) {
                container.microphoneCoordinator.onFinishNight()
                container.sleepSoundRepository.markWakeupReviewWindowIfNeeded(System.currentTimeMillis())
                SleepSoundMonitorService.stopMonitor(this@LucidAlarmService)
            }
            val notification = LucidAlarmNotificationHelper.buildAlarmNotification(
                context = this@LucidAlarmService,
                session = session
            )

            val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }

            ServiceCompat.startForeground(
                this@LucidAlarmService,
                LucidAlarmNotificationHelper.NOTIFICATION_ID,
                notification,
                serviceType
            )

            if (!isPlaying) {
                isPlaying = true
                _isRingingFlow.value = true
                startGentleProgressiveAudio()
                startGentleVibration()
                scheduleAutoSilence()
            }
        }
    }

    private fun startGentleProgressiveAudio() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return

        audioPrepareJob?.cancel()
        audioPrepareJob = serviceScope.launch {
            val preparedPlayer = withContext(Dispatchers.IO) {
                runCatching {
                    MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ALARM)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        setDataSource(this@LucidAlarmService, uri)
                        isLooping = true
                        setVolume(INITIAL_VOLUME, INITIAL_VOLUME)
                        prepare()
                    }
                }.getOrNull()
            } ?: return@launch

            if (!isActive || !isPlaying) {
                runCatching { preparedPlayer.release() }
                return@launch
            }

            preparedPlayer.setOnErrorListener { player, _, _ ->
                runCatching { player.release() }
                if (mediaPlayer === player) {
                    mediaPlayer = null
                }
                true
            }
            mediaPlayer = preparedPlayer
            runCatching { preparedPlayer.start() }

            volumeRampJob?.cancel()
            volumeRampJob = serviceScope.launch {
                val steps = 60
                val stepDelayMs = 500L // 30s gentle fade-in
                for (step in 1..steps) {
                    if (!isActive || !isPlaying) break
                    delay(stepDelayMs)
                    val progress = step.toFloat() / steps.toFloat()
                    val volume = INITIAL_VOLUME + (MAX_GENTLE_VOLUME - INITIAL_VOLUME) * progress
                    runCatching {
                        mediaPlayer?.setVolume(volume, volume)
                    }
                }
            }
        }
    }

    private fun startGentleVibration() {
        val vibrator = getSystemVibrator() ?: return
        if (!vibrator.hasVibrator()) return

        val pattern = longArrayOf(0L, 280L, 900L, 280L, 2200L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val effect = VibrationEffect.createWaveform(pattern, 0)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(pattern, 0)
        }
    }

    private fun stopVibration() {
        runCatching {
            getSystemVibrator()?.cancel()
        }
    }

    private fun getSystemVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun scheduleAutoSilence() {
        autoSilenceJob?.cancel()
        autoSilenceJob = serviceScope.launch {
            delay(AUTO_SILENCE_MS)
            stopAlarmAndSelf()
        }
    }

    private fun acquireServiceWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "oniria:LucidAlarmServiceWakeLock"
        ).apply {
            setReferenceCounted(false)
            acquire(AUTO_SILENCE_MS + 30_000L)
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

    private fun stopAlarmAndSelf() {
        isPlaying = false
        _isRingingFlow.value = false
        MicrophoneCoordinator.getInstance(applicationContext).onAlarmStopped()
        audioPrepareJob?.cancel()
        volumeRampJob?.cancel()
        autoSilenceJob?.cancel()
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
        stopVibration()
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isPlaying = false
        _isRingingFlow.value = false
        MicrophoneCoordinator.getInstance(applicationContext).onAlarmStopped()
        audioPrepareJob?.cancel()
        volumeRampJob?.cancel()
        autoSilenceJob?.cancel()
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        stopVibration()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START_RINGING = "com.example.action.START_LUCID_ALARM_SERVICE"
        const val ACTION_STOP_RINGING = "com.example.action.STOP_LUCID_ALARM_SERVICE"
        const val ACTION_FINISH_NIGHT = "com.example.action.FINISH_LUCID_NIGHT_FROM_SERVICE"

        private const val INITIAL_VOLUME = 0.04f
        private const val MAX_GENTLE_VOLUME = 0.72f
        private const val AUTO_SILENCE_MS = 10 * 60_000L

        private val _isRingingFlow = MutableStateFlow(false)
        val isRingingFlow: StateFlow<Boolean> = _isRingingFlow.asStateFlow()

        fun stopRinging(context: Context) {
            val intent = Intent(context, LucidAlarmService::class.java).apply {
                action = ACTION_STOP_RINGING
            }
            runCatching {
                context.startService(intent)
            }
        }
    }
}
