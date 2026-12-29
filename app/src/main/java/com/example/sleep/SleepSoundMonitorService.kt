package com.example.sleep

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.OniriaApplication
import com.example.R
import com.example.domain.model.SleepMonitorRuntimeState
import com.example.domain.model.SleepSoundEvent
import com.example.ui.util.formatTimeOnly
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
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

data class BatteryMonitorStatus(
    val percent: Int,
    val isCharging: Boolean,
    val isLowAndUnplugged: Boolean
)

object BatteryStatusReader {
    const val LOW_BATTERY_THRESHOLD_PERCENT = 15

    fun read(context: Context): BatteryMonitorStatus {
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        return fromIntent(intent)
    }

    fun fromIntent(intent: Intent?): BatteryMonitorStatus {
        if (intent == null) {
            return BatteryMonitorStatus(percent = 100, isCharging = true, isLowAndUnplugged = false)
        }
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val percent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale.toFloat()).roundToInt().coerceIn(0, 100)
        } else {
            100
        }
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = plugged != 0 ||
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return BatteryMonitorStatus(
            percent = percent,
            isCharging = isCharging,
            isLowAndUnplugged = !isCharging && percent <= LOW_BATTERY_THRESHOLD_PERCENT
        )
    }
}

class SleepSoundMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null
    private var coordinatorObserverJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var classifier: YamnetAudioClassifier? = null
    private var batteryReceiverRegistered = false
    private var activeEngine: SleepAudioTriggerEngine? = null
    private var lastNotificationLabel: String = ""

    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var recordingCallback: AudioManager.AudioRecordingCallback? = null
    private val micSilencedBySystem = AtomicBoolean(false)

    private val coordinator: MicrophoneCoordinator by lazy {
        val app = application as? OniriaApplication
        app?.container?.microphoneCoordinator ?: MicrophoneCoordinator.getInstance(applicationContext)
    }

    private val discardListener: (MonitorPauseReason) -> Unit = { _ ->
        activeEngine?.discardActiveCapture()
    }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                activeEngine?.discardActiveCapture()
                coordinator.onAudioFocusLostChanged(true)
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                coordinator.onAudioFocusLostChanged(false)
            }
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                val battery = BatteryStatusReader.fromIntent(intent)
                val current = _runtimeState.value
                _runtimeState.value = current.copy(
                    batteryPercent = battery.percent,
                    isCharging = battery.isCharging,
                    lowBatteryWarning = battery.isLowAndUnplugged
                )
                updateNotification()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        coordinator.addDiscardMonitorListener(discardListener)
        startObservingCoordinator()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_MONITOR -> {
                val stopStandalone = intent.getBooleanExtra(EXTRA_STOP_STANDALONE, true)
                if (stopStandalone) {
                    coordinator.onStandaloneMonitorStopped()
                }
                stopMonitoringAndSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MONITOR -> {
                if (_runtimeState.value.isServiceRunning) {
                    coordinator.onStandaloneMonitorStopped()
                    stopMonitoringAndSelf()
                } else {
                    startOrRestartMonitoring(
                        explicitDelayMinutes = 0,
                        explicitDeadlineMillis = 0L,
                        isStandalone = true
                    )
                }
                return START_NOT_STICKY
            }
            ACTION_SKIP_DELAY -> {
                val current = _runtimeState.value
                if (current.isServiceRunning && current.isWaitingDelay) {
                    val deadlineMillis = intent.getLongExtra(EXTRA_FINAL_DEADLINE_MILLIS, 0L)
                    startOrRestartMonitoring(
                        explicitDelayMinutes = 0,
                        explicitDeadlineMillis = deadlineMillis,
                        isStandalone = current.isStandaloneSession
                    )
                }
                return START_NOT_STICKY
            }
            else -> {
                val delayMinutes = intent?.getIntExtra(EXTRA_START_DELAY_MINUTES, -1) ?: -1
                val deadlineMillis = intent?.getLongExtra(EXTRA_FINAL_DEADLINE_MILLIS, 0L) ?: 0L
                val isStandalone = intent?.getBooleanExtra(EXTRA_IS_STANDALONE, false) ?: false
                startOrRestartMonitoring(delayMinutes, deadlineMillis, isStandalone)
                return START_NOT_STICKY
            }
        }
    }

    private fun startObservingCoordinator() {
        coordinatorObserverJob?.cancel()
        coordinatorObserverJob = serviceScope.launch {
            coordinator.state.collect { coordState ->
                if (!coordState.isMonitorAllowedToListen) {
                    activeEngine?.discardActiveCapture()
                }
                val label = coordState.notificationStatusLabel()
                val prev = _runtimeState.value
                val externalPause = coordState.externalMicBusy || coordState.audioFocusLost
                if (prev.coordinatorPauseLabel != label || prev.isPausedByExternalAudio != externalPause) {
                    _runtimeState.value = prev.copy(
                        coordinatorPauseLabel = label,
                        isPausedByExternalAudio = externalPause,
                        statusText = if (prev.isServiceRunning) label else prev.statusText
                    )
                }
                if (prev.isServiceRunning && label != lastNotificationLabel) {
                    lastNotificationLabel = label
                    updateNotification()
                }
            }
        }
    }

    private fun startOrRestartMonitoring(
        explicitDelayMinutes: Int,
        explicitDeadlineMillis: Long,
        isStandalone: Boolean
    ) {
        if (!hasMicrophonePermission(this)) {
            _runtimeState.value = SleepMonitorRuntimeState(
                isServiceRunning = false,
                statusText = "Falta permiso de micrófono para iniciar el monitor.",
                coordinatorPauseLabel = "En pausa"
            )
            stopSelf()
            return
        }

        ensureChannel(this)
        acquireWakeLock()
        registerBatteryReceiver()
        registerRecordingCallback()

        val battery = BatteryStatusReader.read(this)
        val initialLabel = coordinator.currentState().notificationStatusLabel()
        lastNotificationLabel = initialLabel
        _runtimeState.value = SleepMonitorRuntimeState(
            isServiceRunning = true,
            isStandaloneSession = isStandalone,
            isWaitingDelay = false,
            endAtMillis = explicitDeadlineMillis,
            batteryPercent = battery.percent,
            isCharging = battery.isCharging,
            lowBatteryWarning = battery.isLowAndUnplugged,
            statusText = initialLabel,
            coordinatorPauseLabel = initialLabel
        )

        val notification = buildNotification(_runtimeState.value)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            serviceType
        )
        notifyWidgets(this)

        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val container = (application as OniriaApplication).container
            val sleepRepo = container.sleepSoundRepository
            val lucidRepo = container.lucidNightRepository

            val config = sleepRepo.getConfig()
            // Standalone monitor runs independently of Lucid Night & does not require legacy `config.enabled`
            if (!isStandalone && !config.autoStartWithLucidNight) {
                coordinator.onFinishNight()
                stopMonitoringAndSelf()
                return@launch
            }

            val nowStart = System.currentTimeMillis()
            val session = lucidRepo.getSession()
            val deadlineMillis = when {
                explicitDeadlineMillis > 0L -> explicitDeadlineMillis
                isStandalone -> config.computeNextEndTimeMillis(nowStart)
                session.isActive && session.finalDeadlineMillis > 0L -> session.finalDeadlineMillis
                else -> 0L
            }

            val delayMins = when {
                explicitDelayMinutes >= 0 -> explicitDelayMinutes.coerceIn(0, 60)
                isStandalone -> config.standaloneStartDelayMinutes.coerceIn(0, 60)
                else -> config.startDelayMinutes.coerceAtLeast(0)
            }
            val resumeAtMillis = nowStart + delayMins * 60_000L

            if (isStandalone) {
                coordinator.onStandaloneMonitorStarted(
                    startDelayMinutes = delayMins,
                    endAtMillis = deadlineMillis,
                    nowMillis = nowStart
                )
            } else if (!coordinator.currentState().isAwake && !coordinator.currentState().alarmActive) {
                coordinator.requestMonitor(
                    delayMinutes = delayMins,
                    finalDeadlineMillis = deadlineMillis,
                    nowMillis = nowStart
                )
            }

            _runtimeState.value = _runtimeState.value.copy(
                endAtMillis = deadlineMillis,
                isStandaloneSession = isStandalone
            )

            if (delayMins > 0) {
                _runtimeState.value = _runtimeState.value.copy(
                    isWaitingDelay = true,
                    delayEndsAtMillis = resumeAtMillis,
                    statusText = "En espera · iniciará a las ${formatTimeOnly(resumeAtMillis)} ($delayMins min)",
                    coordinatorPauseLabel = MonitorPauseReason.DELAY.notificationText
                )
                updateNotification()

                while (isActive && System.currentTimeMillis() < resumeAtMillis) {
                    val now = System.currentTimeMillis()
                    if (deadlineMillis in 1L..now) {
                        if (isStandalone) {
                            coordinator.onStandaloneMonitorStopped()
                        } else {
                            coordinator.onFinishNight()
                        }
                        stopMonitoringAndSelf()
                        return@launch
                    }
                    if (!isStandalone) {
                        val currentSession = lucidRepo.getSession()
                        if (!currentSession.isActive && deadlineMillis > 0L) {
                            coordinator.onFinishNight()
                            stopMonitoringAndSelf()
                            return@launch
                        }
                    }
                    delay(1_000L)
                }
            }

            if (!isActive) return@launch

            val listenLabel = coordinator.currentState().notificationStatusLabel()
            _runtimeState.value = _runtimeState.value.copy(
                isWaitingDelay = false,
                delayEndsAtMillis = 0L,
                statusText = listenLabel,
                coordinatorPauseLabel = listenLabel
            )
            updateNotification()

            runCoordinatedCaptureLoop(
                deadlineMillis = deadlineMillis,
                isStandalone = isStandalone
            )
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun runCoordinatedCaptureLoop(
        deadlineMillis: Long,
        isStandalone: Boolean
    ) = withContext(Dispatchers.IO) {
        val container = (application as OniriaApplication).container
        val sleepRepo = container.sleepSoundRepository
        val lucidRepo = container.lucidNightRepository
        val localClassifier = classifier ?: YamnetAudioClassifier(applicationContext).also {
            classifier = it
        }

        val sampleRate = SleepAudioTriggerEngine.SAMPLE_RATE_HZ
        val minBufBytes = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(sampleRate / 2)

        val initialConfig = sleepRepo.getConfig()
        val engine = SleepAudioTriggerEngine(
            sampleRate = sampleRate,
            clipDurationSeconds = initialConfig.clipDurationSeconds,
            sensitivity = initialConfig.sensitivity,
            minPauseBetweenClipsSeconds = initialConfig.minPauseBetweenClipsSeconds,
            maxClipsPerHour = initialConfig.maxClipsPerHour,
            maxMergedClipSeconds = initialConfig.maxMergedClipSeconds
        )
        activeEngine = engine

        val chunkSize = sampleRate / 10 // 100 ms
        val buffer = ShortArray(chunkSize)
        var audioRecord: AudioRecord? = null
        var lastUiUpdateMillis = 0L
        var lastConfigCheckMillis = 0L
        var latestConfig = initialConfig

        fun releaseRecorder() {
            audioRecord?.let { rec ->
                runCatching { rec.stop() }
                runCatching { rec.release() }
            }
            audioRecord = null
            abandonAudioFocus()
        }

        try {
            while (isActive) {
                val now = System.currentTimeMillis()
                if (deadlineMillis in 1L..now) {
                    if (isStandalone) {
                        coordinator.onStandaloneMonitorStopped()
                    } else {
                        coordinator.onFinishNight()
                    }
                    break
                }

                if (now - lastConfigCheckMillis >= 3_000L) {
                    lastConfigCheckMillis = now
                    latestConfig = sleepRepo.getConfig()
                    if (!isStandalone && !latestConfig.autoStartWithLucidNight) {
                        coordinator.onFinishNight()
                        break
                    }
                    engine.updateSettings(
                        sensitivity = latestConfig.sensitivity,
                        clipDurationSeconds = latestConfig.clipDurationSeconds,
                        minPauseBetweenClipsSeconds = latestConfig.minPauseBetweenClipsSeconds,
                        maxClipsPerHour = latestConfig.maxClipsPerHour,
                        maxMergedClipSeconds = latestConfig.maxMergedClipSeconds
                    )
                    if (!isStandalone && deadlineMillis > 0L && !lucidRepo.getSession().isActive) {
                        coordinator.onFinishNight()
                        break
                    }
                }

                val coordState = coordinator.currentState()

                // Keep AudioRecord released while paused (alarm, manual recording, app playback, awake, external conflict)
                if (!coordState.isMonitorAllowedToListen || micSilencedBySystem.get()) {
                    if (audioRecord != null) {
                        engine.discardActiveCapture()
                        releaseRecorder()
                    }
                    // If external mic or audio focus caused pause, retry periodically without closing the service
                    if (coordState.externalMicBusy || coordState.audioFocusLost || micSilencedBySystem.get()) {
                        delay(RETRY_DELAY_MS)
                        micSilencedBySystem.set(false)
                        if (coordState.externalMicBusy) {
                            coordinator.onExternalMicBusyChanged(false)
                        }
                        if (coordState.audioFocusLost) {
                            coordinator.onAudioFocusLostChanged(false)
                        }
                    } else {
                        delay(PAUSED_POLL_MS)
                    }
                    continue
                }

                if (audioRecord == null) {
                    requestPassiveAudioFocus()
                    val created = runCatching {
                        AudioRecord(
                            MediaRecorder.AudioSource.MIC,
                            sampleRate,
                            AudioFormat.CHANNEL_IN_MONO,
                            AudioFormat.ENCODING_PCM_16BIT,
                            minBufBytes * 2
                        )
                    }.getOrNull()

                    if (created == null || created.state != AudioRecord.STATE_INITIALIZED) {
                        runCatching { created?.release() }
                        abandonAudioFocus()
                        coordinator.onExternalMicBusyChanged(true)
                        delay(RETRY_DELAY_MS)
                        continue
                    }

                    val startedOk = runCatching { created.startRecording() }.isSuccess
                    if (!startedOk) {
                        runCatching { created.release() }
                        abandonAudioFocus()
                        coordinator.onExternalMicBusyChanged(true)
                        delay(RETRY_DELAY_MS)
                        continue
                    }

                    audioRecord = created
                    coordinator.onExternalMicBusyChanged(false)
                    val label = coordinator.currentState().notificationStatusLabel()
                    _runtimeState.value = _runtimeState.value.copy(
                        statusText = label,
                        coordinatorPauseLabel = label
                    )
                    withContext(Dispatchers.Main.immediate) {
                        updateNotification()
                    }
                }

                val activeRecorder = audioRecord ?: continue
                val readCount = activeRecorder.read(buffer, 0, buffer.size)
                if (readCount < 0) {
                    // Microphone preempted or error -> pause & retry without closing service
                    engine.discardActiveCapture()
                    releaseRecorder()
                    coordinator.onExternalMicBusyChanged(true)
                    delay(RETRY_DELAY_MS)
                    continue
                }
                if (readCount == 0) {
                    delay(40L)
                    continue
                }

                // Re-verify priority right before processing chunk
                if (!coordinator.currentState().isMonitorAllowedToListen) {
                    engine.discardActiveCapture()
                    releaseRecorder()
                    continue
                }

                val metrics = engine.processChunk(
                    samples = buffer,
                    sampleCount = readCount,
                    nowMillis = System.currentTimeMillis()
                )

                val clip = metrics.completedClip
                if (clip != null) {
                    val shouldIgnore = coordinator.shouldIgnoreClip(
                        clipTriggeredAtMillis = clip.triggeredAtMillis,
                        clipDurationSeconds = clip.durationSeconds
                    ) || coordinator.currentState().isAnyAppAudioActive
                    if (!shouldIgnore) {
                        val classification = localClassifier.classifySamples(
                            samples = clip.samples,
                            sampleRate = clip.sampleRate,
                            minConfidence = latestConfig.minConfidence
                        )
                        if (YamnetCategoryMapper.shouldDiscardAsBackgroundNoise(classification)) {
                            val prev = _runtimeState.value
                            _runtimeState.value = prev.copy(
                                isCapturingClip = false,
                                currentDb = metrics.currentDb,
                                noiseFloorDb = metrics.noiseFloorDb,
                                clipsThisHour = metrics.clipsInLastHour,
                                discardedNoiseCount = prev.discardedNoiseCount + 1
                            )
                        } else {
                            val eventId = UUID.randomUUID().toString()
                            val clipFile = sleepRepo.createClipFile(clip.triggeredAtMillis, eventId)
                            WavFileCodec.writePcm16Mono(clipFile, clip.samples, clip.sampleRate)
                            val event = SleepSoundEvent(
                                id = eventId,
                                recordedAtMillis = clip.triggeredAtMillis,
                                durationSeconds = clip.durationSeconds,
                                category = classification.category,
                                yamnetLabel = classification.yamnetLabel,
                                confidence = classification.confidence,
                                peakDb = clip.peakDb,
                                audioFilePath = clipFile.absolutePath,
                                starred = false,
                                fileSizeBytes = clipFile.length().coerceAtLeast(0L)
                            )
                            sleepRepo.saveEvent(event)

                            val prev = _runtimeState.value
                            val nextCount = prev.clipsCapturedTonight + 1
                            val label = coordinator.currentState().notificationStatusLabel()
                            val mergedSuffix = if (clip.mergedEventsCount > 1) {
                                " · ${clip.mergedEventsCount} ruidos unidos"
                            } else {
                                ""
                            }
                            _runtimeState.value = prev.copy(
                                isCapturingClip = false,
                                currentDb = metrics.currentDb,
                                noiseFloorDb = metrics.noiseFloorDb,
                                clipsCapturedTonight = nextCount,
                                clipsThisHour = metrics.clipsInLastHour,
                                discardedNoiseCount = metrics.discardedNoiseCount,
                                excessiveEventsWarning = nextCount >= com.example.domain.model.SleepSoundMonitorConfig.EXCESSIVE_EVENTS_PER_NIGHT_THRESHOLD ||
                                    metrics.clipsInLastHour >= latestConfig.maxClipsPerHour,
                                coordinatorPauseLabel = label,
                                statusText = "$label · último: ${event.category.displayName} (${formatTimeOnly(event.recordedAtMillis)})$mergedSuffix"
                            )
                            withContext(Dispatchers.Main.immediate) {
                                updateNotification()
                            }
                        }
                    } else {
                        engine.discardActiveCapture()
                    }
                } else if (metrics.wasDiscardedAsNoise || now - lastUiUpdateMillis >= 300L) {
                    lastUiUpdateMillis = now
                    val prev = _runtimeState.value
                    val label = coordinator.currentState().notificationStatusLabel()
                    val updatedText = if (metrics.isCapturingClip) {
                        "Escuchando · grabando fragmento (máx. ${latestConfig.maxMergedClipSeconds} s)"
                    } else if (metrics.isRateLimited) {
                        "En pausa: límite de ${latestConfig.maxClipsPerHour} fragmentos/hora alcanzado"
                    } else if (prev.clipsCapturedTonight == 0) {
                        label
                    } else {
                        prev.statusText
                    }
                    _runtimeState.value = prev.copy(
                        isCapturingClip = metrics.isCapturingClip,
                        currentDb = metrics.currentDb,
                        noiseFloorDb = metrics.noiseFloorDb,
                        clipsThisHour = metrics.clipsInLastHour,
                        discardedNoiseCount = maxOf(prev.discardedNoiseCount, metrics.discardedNoiseCount),
                        excessiveEventsWarning = prev.clipsCapturedTonight >= com.example.domain.model.SleepSoundMonitorConfig.EXCESSIVE_EVENTS_PER_NIGHT_THRESHOLD ||
                            metrics.clipsInLastHour >= latestConfig.maxClipsPerHour,
                        coordinatorPauseLabel = label,
                        statusText = updatedText
                    )
                }
            }
        } finally {
            activeEngine = null
            releaseRecorder()
        }

        withContext(Dispatchers.Main.immediate) {
            stopMonitoringAndSelf()
        }
    }

    private fun requestPassiveAudioFocus() {
        val manager = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .build()
                audioFocusRequest = request
                manager.requestAudioFocus(request)
            } else {
                @Suppress("DEPRECATION")
                manager.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        }
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { manager.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                manager.abandonAudioFocus(focusChangeListener)
            }
        }
    }

    private fun registerRecordingCallback() {
        if (recordingCallback != null) return
        val manager = audioManager ?: return
        val callback = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val silenced = configs.any { it.isClientSilenced }
                    if (silenced) {
                        micSilencedBySystem.set(true)
                        activeEngine?.discardActiveCapture()
                        coordinator.onExternalMicBusyChanged(true)
                    } else if (configs.isEmpty()) {
                        micSilencedBySystem.set(false)
                    }
                }
            }
        }
        runCatching {
            manager.registerAudioRecordingCallback(callback, null)
            recordingCallback = callback
        }
    }

    private fun unregisterRecordingCallback() {
        val cb = recordingCallback ?: return
        runCatching { audioManager?.unregisterAudioRecordingCallback(cb) }
        recordingCallback = null
    }

    private fun registerBatteryReceiver() {
        if (batteryReceiverRegistered) return
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(batteryReceiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(batteryReceiver, filter)
            }
            batteryReceiverRegistered = true
        }
    }

    private fun unregisterBatteryReceiver() {
        if (!batteryReceiverRegistered) return
        runCatching { unregisterReceiver(batteryReceiver) }
        batteryReceiverRegistered = false
    }

    private fun updateNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(_runtimeState.value))
    }

    private fun buildNotification(state: SleepMonitorRuntimeState): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            action = com.example.widget.OniriaQuickWidgetProvider.ACTION_WIDGET_SOUND_MONITOR
            putExtra(com.example.widget.OniriaQuickWidgetProvider.EXTRA_WIDGET_ACTION, com.example.widget.OniriaQuickWidgetProvider.ACTION_WIDGET_SOUND_MONITOR)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, SleepSoundMonitorService::class.java).apply {
            action = ACTION_STOP_MONITOR
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            REQ_STOP_MONITOR,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusLabel = coordinator.currentState().notificationStatusLabel()
        val title = formatNotificationTitle(
            statusLabel = statusLabel,
            lowBatteryWarning = state.lowBatteryWarning,
            batteryPercent = state.batteryPercent,
            clipsCaptured = state.clipsCapturedTonight
        )

        val body = if (state.lowBatteryWarning) {
            "$statusLabel · Batería baja sin cargar (${state.batteryPercent}%). Conecta el cargador para no interrumpir la noche."
        } else {
            state.statusText.ifBlank { statusLabel }
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(contentPendingIntent)
            .addAction(
                R.mipmap.ic_launcher,
                "Detener monitor",
                stopPendingIntent
            )
            .build()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "oniria:SleepSoundMonitorWakeLock"
        ).apply {
            setReferenceCounted(false)
            acquire(12 * 60 * 60_000L)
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

    private fun stopMonitoringAndSelf() {
        monitorJob?.cancel()
        monitorJob = null
        activeEngine?.discardActiveCapture()
        activeEngine = null
        unregisterRecordingCallback()
        abandonAudioFocus()
        unregisterBatteryReceiver()
        releaseWakeLock()
        _runtimeState.value = _runtimeState.value.copy(
            isServiceRunning = false,
            isStandaloneSession = false,
            isWaitingDelay = false,
            isCapturingClip = false,
            delayEndsAtMillis = 0L,
            endAtMillis = 0L
        )
        notifyWidgets(this)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        coordinator.removeDiscardMonitorListener(discardListener)
        coordinatorObserverJob?.cancel()
        monitorJob?.cancel()
        activeEngine?.discardActiveCapture()
        activeEngine = null
        unregisterRecordingCallback()
        abandonAudioFocus()
        unregisterBatteryReceiver()
        releaseWakeLock()
        classifier?.close()
        classifier = null
        _runtimeState.value = _runtimeState.value.copy(
            isServiceRunning = false,
            isStandaloneSession = false,
            isWaitingDelay = false,
            isCapturingClip = false,
            delayEndsAtMillis = 0L,
            endAtMillis = 0L
        )
        notifyWidgets(this)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "oniria_sleep_sound_monitor_v1"
        const val NOTIFICATION_ID = 7709

        const val ACTION_START_MONITOR = "com.example.action.START_SLEEP_SOUND_MONITOR"
        const val ACTION_STOP_MONITOR = "com.example.action.STOP_SLEEP_SOUND_MONITOR"
        const val ACTION_TOGGLE_MONITOR = "com.example.action.TOGGLE_SLEEP_SOUND_MONITOR"
        const val ACTION_SKIP_DELAY = "com.example.action.SKIP_SLEEP_SOUND_DELAY"

        const val EXTRA_START_DELAY_MINUTES = "extra_start_delay_minutes"
        const val EXTRA_FINAL_DEADLINE_MILLIS = "extra_final_deadline_millis"
        const val EXTRA_IS_STANDALONE = "extra_is_standalone"
        const val EXTRA_STOP_STANDALONE = "extra_stop_standalone"

        private const val REQ_OPEN_APP = 7710
        private const val REQ_STOP_MONITOR = 7711
        private const val PAUSED_POLL_MS = 350L
        private const val RETRY_DELAY_MS = 4_000L

        private val _runtimeState = MutableStateFlow(SleepMonitorRuntimeState())
        val runtimeState: StateFlow<SleepMonitorRuntimeState> = _runtimeState.asStateFlow()

        fun formatNotificationTitle(
            statusLabel: String,
            lowBatteryWarning: Boolean,
            batteryPercent: Int,
            clipsCaptured: Int
        ): String {
            return when {
                lowBatteryWarning -> "$statusLabel · Batería baja ($batteryPercent%)"
                statusLabel == MonitorPauseReason.NONE.notificationText ->
                    "$statusLabel ($clipsCaptured eventos)"
                else -> statusLabel
            }
        }

        fun hasMicrophonePermission(context: Context): Boolean {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        }

        fun startMonitor(
            context: Context,
            delayMinutes: Int,
            finalDeadlineMillis: Long,
            isStandalone: Boolean = false
        ) {
            if (!hasMicrophonePermission(context)) return
            val intent = Intent(context, SleepSoundMonitorService::class.java).apply {
                action = ACTION_START_MONITOR
                putExtra(EXTRA_START_DELAY_MINUTES, delayMinutes)
                putExtra(EXTRA_FINAL_DEADLINE_MILLIS, finalDeadlineMillis)
                putExtra(EXTRA_IS_STANDALONE, isStandalone)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stopMonitor(context: Context, stopStandalone: Boolean = true) {
            val intent = Intent(context, SleepSoundMonitorService::class.java).apply {
                action = ACTION_STOP_MONITOR
                putExtra(EXTRA_STOP_STANDALONE, stopStandalone)
            }
            runCatching {
                context.startService(intent)
            }
            _runtimeState.value = _runtimeState.value.copy(
                isServiceRunning = false,
                isStandaloneSession = false,
                isWaitingDelay = false,
                isCapturingClip = false,
                delayEndsAtMillis = 0L,
                endAtMillis = 0L
            )
            notifyWidgets(context)
        }

        fun toggleStandaloneMonitor(context: Context): Boolean {
            if (_runtimeState.value.isServiceRunning) {
                stopMonitor(context, stopStandalone = true)
                return false
            }
            if (!hasMicrophonePermission(context)) return false
            val intent = Intent(context, SleepSoundMonitorService::class.java).apply {
                action = ACTION_TOGGLE_MONITOR
                putExtra(EXTRA_IS_STANDALONE, true)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
            return true
        }

        fun notifyWidgets(context: Context) {
            runCatching {
                com.example.widget.OniriaQuickWidgetProvider.updateAllWidgets(context)
            }
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Monitor nocturno de sonidos",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mantiene el monitor nocturno activo de forma local y silenciosa."
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }
}
