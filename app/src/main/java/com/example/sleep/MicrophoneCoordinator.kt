package com.example.sleep

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Exclusive owner of the device microphone inside Oniria.
 * Priority strictly enforced: ALARMA > GRABACION_MANUAL > MONITOR > IDLE.
 */
enum class MicOwner(val priority: Int) {
    IDLE(0),
    MONITOR(1),
    GRABACION_MANUAL(2),
    ALARMA(3);

    companion object {
        fun fromName(raw: String?): MicOwner =
            entries.firstOrNull { it.name == raw } ?: IDLE
    }
}

enum class MonitorPauseReason(val notificationText: String) {
    NONE("Escuchando"),
    DELAY("En espera"),
    ALARM("En pausa: alarma"),
    MANUAL_RECORDING("En pausa: grabando"),
    AWAKE("En pausa: despierto"),
    APP_PLAYBACK("En pausa: audio de la app"),
    EXTERNAL_MIC("En pausa: otra app usa el micrófono"),
    AUDIO_FOCUS("En pausa: foco de audio");

    companion object {
        fun fromName(raw: String?): MonitorPauseReason =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

data class MicCoordinatorState(
    val owner: MicOwner = MicOwner.IDLE,
    val previousOwnerBeforeManual: MicOwner = MicOwner.IDLE,
    val nightInProgress: Boolean = false,
    val standaloneMonitorActive: Boolean = false,
    val standaloneEndAtMillis: Long = 0L,
    val isAwake: Boolean = false,
    val monitorEnabledForNight: Boolean = false,
    val monitorResumeAtMillis: Long = 0L,
    val finalDeadlineMillis: Long = 0L,
    val alarmActive: Boolean = false,
    val manualRecordingActive: Boolean = false,
    val meditationPlaying: Boolean = false,
    val voiceGuideSpeaking: Boolean = false,
    val externalMicBusy: Boolean = false,
    val audioFocusLost: Boolean = false,
    val lastAppAudioEndedAtMillis: Long = 0L,
    val manualRecordingSavedByAlarm: Boolean = false,
    val discardCaptureSequence: Long = 0L,
    val pauseReason: MonitorPauseReason = MonitorPauseReason.NONE
) {
    val isAnyAppAudioActive: Boolean
        get() = alarmActive || meditationPlaying || voiceGuideSpeaking

    val isMonitorSessionActive: Boolean
        get() = standaloneMonitorActive || (nightInProgress && monitorEnabledForNight)

    val isMonitorAllowedToListen: Boolean
        get() = owner == MicOwner.MONITOR &&
            isMonitorSessionActive &&
            !isAwake &&
            !alarmActive &&
            !manualRecordingActive &&
            !meditationPlaying &&
            !voiceGuideSpeaking &&
            !externalMicBusy &&
            !audioFocusLost

    fun notificationStatusLabel(nowMillis: Long = System.currentTimeMillis()): String {
        return when {
            alarmActive || owner == MicOwner.ALARMA -> MonitorPauseReason.ALARM.notificationText
            manualRecordingActive || owner == MicOwner.GRABACION_MANUAL ->
                MonitorPauseReason.MANUAL_RECORDING.notificationText
            externalMicBusy -> MonitorPauseReason.EXTERNAL_MIC.notificationText
            audioFocusLost -> MonitorPauseReason.AUDIO_FOCUS.notificationText
            meditationPlaying || voiceGuideSpeaking -> MonitorPauseReason.APP_PLAYBACK.notificationText
            isAwake -> MonitorPauseReason.AWAKE.notificationText
            monitorResumeAtMillis > nowMillis -> MonitorPauseReason.DELAY.notificationText
            owner == MicOwner.MONITOR && isMonitorSessionActive ->
                MonitorPauseReason.NONE.notificationText
            else -> pauseReason.notificationText
        }
    }
}

sealed interface MicCoordinatorEvent {
    /** Emitted when an alarm preempts an active manual recording; UI/dictation must save the audio file. */
    data object SaveManualRecordingForAlarm : MicCoordinatorEvent

    /** Emitted when monitor must immediately discard any active capture buffer and pre-roll. */
    data class DiscardMonitorCapture(val reason: MonitorPauseReason) : MicCoordinatorEvent
}

interface MicStateStore {
    fun load(): MicCoordinatorState
    fun save(state: MicCoordinatorState)
    fun clear()
}

class InMemoryMicStateStore : MicStateStore {
    private var snapshot: MicCoordinatorState = MicCoordinatorState()
    override fun load(): MicCoordinatorState = snapshot
    override fun save(state: MicCoordinatorState) {
        snapshot = state
    }
    override fun clear() {
        snapshot = MicCoordinatorState()
    }
}

class SharedPrefsMicStateStore(context: Context) : MicStateStore {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    override fun load(): MicCoordinatorState {
        if (!prefs.contains(KEY_OWNER)) return MicCoordinatorState()
        return MicCoordinatorState(
            owner = MicOwner.fromName(prefs.getString(KEY_OWNER, MicOwner.IDLE.name)),
            previousOwnerBeforeManual = MicOwner.fromName(
                prefs.getString(KEY_PREV_OWNER, MicOwner.IDLE.name)
            ),
            nightInProgress = prefs.getBoolean(KEY_NIGHT_IN_PROGRESS, false),
            standaloneMonitorActive = prefs.getBoolean(KEY_STANDALONE_MONITOR_ACTIVE, false),
            standaloneEndAtMillis = prefs.getLong(KEY_STANDALONE_END_AT, 0L),
            isAwake = prefs.getBoolean(KEY_IS_AWAKE, false),
            monitorEnabledForNight = prefs.getBoolean(KEY_MONITOR_ENABLED, false),
            monitorResumeAtMillis = prefs.getLong(KEY_MONITOR_RESUME_AT, 0L),
            finalDeadlineMillis = prefs.getLong(KEY_FINAL_DEADLINE, 0L),
            alarmActive = prefs.getBoolean(KEY_ALARM_ACTIVE, false),
            manualRecordingActive = prefs.getBoolean(KEY_MANUAL_ACTIVE, false),
            lastAppAudioEndedAtMillis = prefs.getLong(KEY_LAST_APP_AUDIO_ENDED, 0L),
            manualRecordingSavedByAlarm = prefs.getBoolean(KEY_MANUAL_SAVED_BY_ALARM, false),
            discardCaptureSequence = prefs.getLong(KEY_DISCARD_SEQ, 0L),
            pauseReason = MonitorPauseReason.fromName(
                prefs.getString(KEY_PAUSE_REASON, MonitorPauseReason.NONE.name)
            )
        )
    }

    override fun save(state: MicCoordinatorState) {
        prefs.edit()
            .putString(KEY_OWNER, state.owner.name)
            .putString(KEY_PREV_OWNER, state.previousOwnerBeforeManual.name)
            .putBoolean(KEY_NIGHT_IN_PROGRESS, state.nightInProgress)
            .putBoolean(KEY_STANDALONE_MONITOR_ACTIVE, state.standaloneMonitorActive)
            .putLong(KEY_STANDALONE_END_AT, state.standaloneEndAtMillis)
            .putBoolean(KEY_IS_AWAKE, state.isAwake)
            .putBoolean(KEY_MONITOR_ENABLED, state.monitorEnabledForNight)
            .putLong(KEY_MONITOR_RESUME_AT, state.monitorResumeAtMillis)
            .putLong(KEY_FINAL_DEADLINE, state.finalDeadlineMillis)
            .putBoolean(KEY_ALARM_ACTIVE, state.alarmActive)
            .putBoolean(KEY_MANUAL_ACTIVE, state.manualRecordingActive)
            .putLong(KEY_LAST_APP_AUDIO_ENDED, state.lastAppAudioEndedAtMillis)
            .putBoolean(KEY_MANUAL_SAVED_BY_ALARM, state.manualRecordingSavedByAlarm)
            .putLong(KEY_DISCARD_SEQ, state.discardCaptureSequence)
            .putString(KEY_PAUSE_REASON, state.pauseReason.name)
            .commit()
    }

    override fun clear() {
        prefs.edit().clear().commit()
    }

    companion object {
        private const val PREFS_NAME = "oniria_mic_coordinator"
        private const val KEY_OWNER = "owner"
        private const val KEY_PREV_OWNER = "previous_owner_before_manual"
        private const val KEY_NIGHT_IN_PROGRESS = "night_in_progress"
        private const val KEY_STANDALONE_MONITOR_ACTIVE = "standalone_monitor_active"
        private const val KEY_STANDALONE_END_AT = "standalone_end_at_millis"
        private const val KEY_IS_AWAKE = "is_awake"
        private const val KEY_MONITOR_ENABLED = "monitor_enabled_for_night"
        private const val KEY_MONITOR_RESUME_AT = "monitor_resume_at_millis"
        private const val KEY_FINAL_DEADLINE = "final_deadline_millis"
        private const val KEY_ALARM_ACTIVE = "alarm_active"
        private const val KEY_MANUAL_ACTIVE = "manual_recording_active"
        private const val KEY_LAST_APP_AUDIO_ENDED = "last_app_audio_ended_at_millis"
        private const val KEY_MANUAL_SAVED_BY_ALARM = "manual_saved_by_alarm"
        private const val KEY_DISCARD_SEQ = "discard_seq"
        private const val KEY_PAUSE_REASON = "pause_reason"
    }
}

/**
 * Single centralized microphone coordinator enforcing exclusive ownership:
 * ALARMA > GRABACION_MANUAL > MONITOR > IDLE.
 */
class MicrophoneCoordinator(
    private val store: MicStateStore = InMemoryMicStateStore()
) {
    private val lock = Any()
    private val _state = MutableStateFlow(store.load())
    val state: StateFlow<MicCoordinatorState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<MicCoordinatorEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<MicCoordinatorEvent> = _events.asSharedFlow()

    private val alarmInterruptListeners = CopyOnWriteArraySet<() -> Unit>()
    private val discardMonitorListeners = CopyOnWriteArraySet<(MonitorPauseReason) -> Unit>()

    fun currentState(): MicCoordinatorState = _state.value

    fun addAlarmInterruptListener(listener: () -> Unit) {
        alarmInterruptListeners.add(listener)
    }

    fun removeAlarmInterruptListener(listener: () -> Unit) {
        alarmInterruptListeners.remove(listener)
    }

    fun addDiscardMonitorListener(listener: (MonitorPauseReason) -> Unit) {
        discardMonitorListeners.add(listener)
    }

    fun removeDiscardMonitorListener(listener: (MonitorPauseReason) -> Unit) {
        discardMonitorListeners.remove(listener)
    }

    /**
     * Starts a lucid night session and optionally requests MONITOR after [startDelayMinutes].
     */
    fun onNightStarted(
        monitorEnabled: Boolean,
        startDelayMinutes: Int,
        finalDeadlineMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): MicCoordinatorState {
        return updateState { current ->
            val resumeAt = if (monitorEnabled) {
                nowMillis + startDelayMinutes.coerceAtLeast(0) * 60_000L
            } else {
                0L
            }
            val keepMonitor = monitorEnabled || current.standaloneMonitorActive
            val nextOwner = when {
                current.alarmActive -> MicOwner.ALARMA
                current.manualRecordingActive -> MicOwner.GRABACION_MANUAL
                keepMonitor -> MicOwner.MONITOR
                else -> MicOwner.IDLE
            }
            val nextPrev = if (current.manualRecordingActive && keepMonitor) {
                MicOwner.MONITOR
            } else {
                current.previousOwnerBeforeManual
            }
            val updated = current.copy(
                owner = nextOwner,
                previousOwnerBeforeManual = nextPrev,
                nightInProgress = true,
                isAwake = false,
                monitorEnabledForNight = monitorEnabled,
                monitorResumeAtMillis = resumeAt,
                finalDeadlineMillis = finalDeadlineMillis,
                manualRecordingSavedByAlarm = false
            )
            updated.copy(pauseReason = computePauseReason(updated, nowMillis))
        }
    }

    /**
     * Starts an independent sound monitor session (decoupled from Lucid Night alarms).
     * Still strictly respects ALARMA > GRABACION_MANUAL > MONITOR priority.
     */
    fun onStandaloneMonitorStarted(
        startDelayMinutes: Int = 0,
        endAtMillis: Long = 0L,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        var granted = false
        updateState { current ->
            val resumeAt = if (startDelayMinutes > 0) {
                nowMillis + startDelayMinutes * 60_000L
            } else {
                0L
            }
            if (current.alarmActive || current.manualRecordingActive) {
                granted = false
                val updated = current.copy(
                    standaloneMonitorActive = true,
                    standaloneEndAtMillis = endAtMillis,
                    monitorResumeAtMillis = resumeAt
                )
                updated.copy(pauseReason = computePauseReason(updated, nowMillis))
            } else {
                granted = true
                val updated = current.copy(
                    owner = MicOwner.MONITOR,
                    standaloneMonitorActive = true,
                    standaloneEndAtMillis = endAtMillis,
                    isAwake = false,
                    monitorResumeAtMillis = resumeAt
                )
                updated.copy(pauseReason = computePauseReason(updated, nowMillis))
            }
        }
        return granted
    }

    /**
     * Stops an independent sound monitor session without disturbing Lucid Night alarms.
     */
    fun onStandaloneMonitorStopped(): MicCoordinatorState {
        var shouldDiscardMonitor = false
        val updated = updateState { current ->
            val keepNightMonitor = current.nightInProgress && current.monitorEnabledForNight && !current.isAwake
            shouldDiscardMonitor = current.owner == MicOwner.MONITOR && !keepNightMonitor
            val nextOwner = when {
                current.alarmActive -> MicOwner.ALARMA
                current.manualRecordingActive -> MicOwner.GRABACION_MANUAL
                keepNightMonitor -> MicOwner.MONITOR
                else -> MicOwner.IDLE
            }
            val next = current.copy(
                owner = nextOwner,
                previousOwnerBeforeManual = if (current.manualRecordingActive && !keepNightMonitor) {
                    MicOwner.IDLE
                } else {
                    current.previousOwnerBeforeManual
                },
                standaloneMonitorActive = false,
                standaloneEndAtMillis = 0L,
                monitorResumeAtMillis = if (keepNightMonitor) current.monitorResumeAtMillis else 0L,
                discardCaptureSequence = if (shouldDiscardMonitor) {
                    current.discardCaptureSequence + 1L
                } else {
                    current.discardCaptureSequence
                }
            )
            next.copy(pauseReason = computePauseReason(next, System.currentTimeMillis()))
        }
        if (shouldDiscardMonitor) {
            notifyDiscardMonitor(MonitorPauseReason.NONE)
        }
        return updated
    }

    /**
     * Explicitly requests MONITOR ownership (only granted if higher-priority owner is not active).
     */
    fun requestMonitor(
        delayMinutes: Int = 0,
        finalDeadlineMillis: Long? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        var granted = false
        updateState { current ->
            val deadline = finalDeadlineMillis ?: current.finalDeadlineMillis
            if (current.alarmActive || current.manualRecordingActive) {
                granted = false
                current.copy(
                    monitorEnabledForNight = true,
                    finalDeadlineMillis = deadline,
                    pauseReason = computePauseReason(
                        current.copy(monitorEnabledForNight = true),
                        nowMillis
                    )
                )
            } else {
                granted = true
                val resumeAt = if (delayMinutes > 0) {
                    nowMillis + delayMinutes * 60_000L
                } else {
                    0L
                }
                val updated = current.copy(
                    owner = MicOwner.MONITOR,
                    nightInProgress = true,
                    isAwake = false,
                    monitorEnabledForNight = true,
                    monitorResumeAtMillis = resumeAt,
                    finalDeadlineMillis = deadline
                )
                updated.copy(pauseReason = computePauseReason(updated, nowMillis))
            }
        }
        return granted
    }

    /**
     * Called when an alarm begins ringing.
     * Priority ALARMA preempts both MONITOR (discarding current clip) and GRABACION_MANUAL (saving it).
     * Marks the night as awake ("despierto").
     */
    fun onAlarmStarted(nowMillis: Long = System.currentTimeMillis()): MicCoordinatorState {
        var shouldInterruptManual = false
        var shouldDiscardMonitor = false

        val updated = updateState { current ->
            val wasMonitor = current.owner == MicOwner.MONITOR || current.isMonitorSessionActive
            val wasManual = current.owner == MicOwner.GRABACION_MANUAL || current.manualRecordingActive
            shouldDiscardMonitor = wasMonitor
            shouldInterruptManual = wasManual

            val nextSeq = if (wasMonitor) current.discardCaptureSequence + 1L else current.discardCaptureSequence
            val next = current.copy(
                owner = MicOwner.ALARMA,
                previousOwnerBeforeManual = MicOwner.IDLE,
                alarmActive = true,
                isAwake = true,
                manualRecordingActive = false,
                manualRecordingSavedByAlarm = wasManual,
                discardCaptureSequence = nextSeq,
                monitorResumeAtMillis = 0L,
                pauseReason = MonitorPauseReason.ALARM
            )
            next
        }

        if (shouldDiscardMonitor) {
            notifyDiscardMonitor(MonitorPauseReason.ALARM)
        }
        if (shouldInterruptManual) {
            notifyInterruptManualForAlarm()
        }
        return updated
    }

    /**
     * Called when alarm ringing stops. Night stays marked "despierto" until user taps
     * "Volver a dormir" or "Terminar noche".
     */
    fun onAlarmStopped(nowMillis: Long = System.currentTimeMillis()): MicCoordinatorState {
        return updateState { current ->
            if (!current.alarmActive && current.owner != MicOwner.ALARMA) {
                current
            } else {
                val updated = current.copy(
                    owner = MicOwner.IDLE,
                    alarmActive = false,
                    lastAppAudioEndedAtMillis = maxOf(current.lastAppAudioEndedAtMillis, nowMillis)
                )
                updated.copy(pauseReason = computePauseReason(updated, nowMillis))
            }
        }
    }

    /**
     * Called when user taps "Grabar sueño" or starts dictating.
     * Preempts MONITOR (discarding any in-flight clip); cannot preempt ALARMA.
     */
    fun onManualRecordingStarted(nowMillis: Long = System.currentTimeMillis()): Boolean {
        var granted = false
        var shouldDiscardMonitor = false

        updateState { current ->
            if (current.alarmActive || current.owner == MicOwner.ALARMA) {
                granted = false
                current
            } else {
                granted = true
                val prev = if (current.owner == MicOwner.GRABACION_MANUAL) {
                    current.previousOwnerBeforeManual
                } else {
                    current.owner
                }
                shouldDiscardMonitor = prev == MicOwner.MONITOR ||
                    (current.isMonitorSessionActive && !current.isAwake)
                val nextSeq = if (shouldDiscardMonitor) {
                    current.discardCaptureSequence + 1L
                } else {
                    current.discardCaptureSequence
                }
                current.copy(
                    owner = MicOwner.GRABACION_MANUAL,
                    previousOwnerBeforeManual = prev,
                    manualRecordingActive = true,
                    manualRecordingSavedByAlarm = false,
                    discardCaptureSequence = nextSeq,
                    pauseReason = MonitorPauseReason.MANUAL_RECORDING
                )
            }
        }

        if (shouldDiscardMonitor) {
            notifyDiscardMonitor(MonitorPauseReason.MANUAL_RECORDING)
        }
        return granted
    }

    /**
     * Called when manual recording finishes or is cancelled.
     * Restores previous owner (e.g., MONITOR if night or standalone monitor is active and user is not awake).
     */
    fun onManualRecordingFinished(
        nowMillis: Long = System.currentTimeMillis()
    ): MicCoordinatorState {
        return updateState { current ->
            if (current.alarmActive || current.owner == MicOwner.ALARMA) {
                current.copy(manualRecordingActive = false)
            } else if (current.owner != MicOwner.GRABACION_MANUAL && !current.manualRecordingActive) {
                current
            } else {
                val restoreMonitor = current.previousOwnerBeforeManual == MicOwner.MONITOR &&
                    current.isMonitorSessionActive &&
                    !current.isAwake
                val nextOwner = if (restoreMonitor) MicOwner.MONITOR else MicOwner.IDLE
                val updated = current.copy(
                    owner = nextOwner,
                    previousOwnerBeforeManual = MicOwner.IDLE,
                    manualRecordingActive = false
                )
                updated.copy(pauseReason = computePauseReason(updated, nowMillis))
            }
        }
    }

    /**
     * Called when user taps "Volver a dormir". Clears awake state and schedules monitor
     * to resume after [sleepLatencyMinutes].
     */
    fun onBackToSleep(
        sleepLatencyMinutes: Int,
        finalDeadlineMillis: Long,
        monitorEnabled: Boolean = _state.value.monitorEnabledForNight,
        nowMillis: Long = System.currentTimeMillis()
    ): MicCoordinatorState {
        return updateState { current ->
            val resumeAt = if (monitorEnabled) {
                nowMillis + sleepLatencyMinutes.coerceAtLeast(0) * 60_000L
            } else {
                0L
            }
            val nextOwner = when {
                current.manualRecordingActive -> MicOwner.GRABACION_MANUAL
                monitorEnabled -> MicOwner.MONITOR
                else -> MicOwner.IDLE
            }
            val updated = current.copy(
                owner = nextOwner,
                previousOwnerBeforeManual = if (current.manualRecordingActive && monitorEnabled) {
                    MicOwner.MONITOR
                } else {
                    MicOwner.IDLE
                },
                nightInProgress = true,
                isAwake = false,
                alarmActive = false,
                monitorEnabledForNight = monitorEnabled,
                monitorResumeAtMillis = resumeAt,
                finalDeadlineMillis = finalDeadlineMillis,
                manualRecordingSavedByAlarm = false
            )
            updated.copy(pauseReason = computePauseReason(updated, nowMillis))
        }
    }

    /**
     * Called when user taps "Terminar noche" or when the final alarm deadline is reached.
     * Stops monitor and resets night coordination state on disk.
     */
    fun onFinishNight(): MicCoordinatorState {
        var shouldDiscardMonitor = false
        val updated = updateState { current ->
            val keepStandalone = current.standaloneMonitorActive
            shouldDiscardMonitor = !keepStandalone &&
                (current.owner == MicOwner.MONITOR || current.monitorEnabledForNight)
            MicCoordinatorState(
                owner = if (keepStandalone && !current.alarmActive && !current.manualRecordingActive) {
                    MicOwner.MONITOR
                } else {
                    MicOwner.IDLE
                },
                nightInProgress = false,
                standaloneMonitorActive = keepStandalone,
                standaloneEndAtMillis = if (keepStandalone) current.standaloneEndAtMillis else 0L,
                isAwake = false,
                monitorEnabledForNight = false,
                monitorResumeAtMillis = if (keepStandalone) current.monitorResumeAtMillis else 0L,
                finalDeadlineMillis = 0L,
                alarmActive = false,
                manualRecordingActive = false,
                meditationPlaying = current.meditationPlaying,
                voiceGuideSpeaking = current.voiceGuideSpeaking,
                externalMicBusy = false,
                audioFocusLost = false,
                lastAppAudioEndedAtMillis = current.lastAppAudioEndedAtMillis,
                manualRecordingSavedByAlarm = false,
                discardCaptureSequence = if (shouldDiscardMonitor) {
                    current.discardCaptureSequence + 1L
                } else {
                    current.discardCaptureSequence
                },
                pauseReason = MonitorPauseReason.NONE
            )
        }
        if (shouldDiscardMonitor) {
            notifyDiscardMonitor(MonitorPauseReason.NONE)
        }
        return updated
    }

    fun onMeditationPlaybackChanged(
        playing: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): MicCoordinatorState {
        var shouldDiscard = false
        val updated = updateState { current ->
            if (current.meditationPlaying == playing) return@updateState current
            if (playing && current.owner == MicOwner.MONITOR) {
                shouldDiscard = true
            }
            val next = current.copy(
                meditationPlaying = playing,
                lastAppAudioEndedAtMillis = if (!playing) nowMillis else current.lastAppAudioEndedAtMillis,
                discardCaptureSequence = if (shouldDiscard) {
                    current.discardCaptureSequence + 1L
                } else {
                    current.discardCaptureSequence
                }
            )
            next.copy(pauseReason = computePauseReason(next, nowMillis))
        }
        if (shouldDiscard) {
            notifyDiscardMonitor(MonitorPauseReason.APP_PLAYBACK)
        }
        return updated
    }

    fun onVoiceGuideSpeakingChanged(
        speaking: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): MicCoordinatorState {
        var shouldDiscard = false
        val updated = updateState { current ->
            if (current.voiceGuideSpeaking == speaking) return@updateState current
            if (speaking && current.owner == MicOwner.MONITOR) {
                shouldDiscard = true
            }
            val next = current.copy(
                voiceGuideSpeaking = speaking,
                lastAppAudioEndedAtMillis = if (!speaking) nowMillis else current.lastAppAudioEndedAtMillis,
                discardCaptureSequence = if (shouldDiscard) {
                    current.discardCaptureSequence + 1L
                } else {
                    current.discardCaptureSequence
                }
            )
            next.copy(pauseReason = computePauseReason(next, nowMillis))
        }
        if (shouldDiscard) {
            notifyDiscardMonitor(MonitorPauseReason.APP_PLAYBACK)
        }
        return updated
    }

    fun onExternalMicBusyChanged(
        busy: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): MicCoordinatorState {
        var shouldDiscard = false
        val updated = updateState { current ->
            if (current.externalMicBusy == busy) return@updateState current
            if (busy && current.owner == MicOwner.MONITOR) {
                shouldDiscard = true
            }
            val next = current.copy(
                externalMicBusy = busy,
                discardCaptureSequence = if (shouldDiscard) {
                    current.discardCaptureSequence + 1L
                } else {
                    current.discardCaptureSequence
                }
            )
            next.copy(pauseReason = computePauseReason(next, nowMillis))
        }
        if (shouldDiscard) {
            notifyDiscardMonitor(MonitorPauseReason.EXTERNAL_MIC)
        }
        return updated
    }

    fun onAudioFocusLostChanged(
        lost: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): MicCoordinatorState {
        var shouldDiscard = false
        val updated = updateState { current ->
            if (current.audioFocusLost == lost) return@updateState current
            if (lost && current.owner == MicOwner.MONITOR) {
                shouldDiscard = true
            }
            val next = current.copy(
                audioFocusLost = lost,
                discardCaptureSequence = if (shouldDiscard) {
                    current.discardCaptureSequence + 1L
                } else {
                    current.discardCaptureSequence
                }
            )
            next.copy(pauseReason = computePauseReason(next, nowMillis))
        }
        if (shouldDiscard) {
            notifyDiscardMonitor(MonitorPauseReason.AUDIO_FOCUS)
        }
        return updated
    }

    fun clearManualRecordingSavedFlag() {
        updateState { current ->
            if (!current.manualRecordingSavedByAlarm) current
            else current.copy(manualRecordingSavedByAlarm = false)
        }
    }

    /**
     * Checks whether a sleep sound clip triggered at [clipTriggeredAtMillis] should be ignored
     * because it overlaps with the alarm, meditation playback, or voice guide (including a short
     * acoustic tail after playback stops).
     */
    fun shouldIgnoreClip(
        clipTriggeredAtMillis: Long,
        clipDurationSeconds: Int,
        nowMillis: Long = System.currentTimeMillis(),
        graceTailMs: Long = APP_AUDIO_GRACE_TAIL_MS
    ): Boolean {
        val current = _state.value
        if (current.owner != MicOwner.MONITOR) return true
        if (current.isAwake || current.isAnyAppAudioActive) return true
        if (current.externalMicBusy || current.audioFocusLost) return true

        val clipStartWithPreRoll = clipTriggeredAtMillis - 3_000L
        val clipEndMillis = maxOf(
            nowMillis,
            clipTriggeredAtMillis + clipDurationSeconds.coerceAtLeast(1) * 1_000L
        )
        val audioEnded = current.lastAppAudioEndedAtMillis
        if (audioEnded > 0L && clipStartWithPreRoll <= audioEnded + graceTailMs && clipEndMillis >= audioEnded - graceTailMs) {
            return true
        }
        return false
    }

    /**
     * Restores persisted night state after app process kill or device reboot.
     * Returns whether the sleep sound monitor service should be restarted.
     */
    fun restoreAfterRestart(
        lucidSessionActive: Boolean,
        monitorConfigEnabled: Boolean,
        finalDeadlineMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): RestoreDecision {
        var decision = RestoreDecision(shouldStartMonitor = false, remainingDelayMinutes = 0)
        updateState { _ ->
            val persisted = store.load()
            val validStandalone = persisted.standaloneMonitorActive &&
                (persisted.standaloneEndAtMillis == 0L || persisted.standaloneEndAtMillis > nowMillis)
            val validLucid = lucidSessionActive && (finalDeadlineMillis == 0L || finalDeadlineMillis > nowMillis)

            if (!validStandalone && !validLucid) {
                MicCoordinatorState(
                    owner = MicOwner.IDLE,
                    nightInProgress = false,
                    standaloneMonitorActive = false,
                    standaloneEndAtMillis = 0L,
                    isAwake = false,
                    monitorEnabledForNight = false,
                    monitorResumeAtMillis = 0L,
                    finalDeadlineMillis = 0L,
                    alarmActive = false,
                    manualRecordingActive = false,
                    pauseReason = MonitorPauseReason.NONE
                )
            } else {
                val shouldMonitorForNight = validLucid &&
                    monitorConfigEnabled &&
                    (persisted.nightInProgress || persisted.monitorEnabledForNight) &&
                    !persisted.isAwake
                val shouldMonitor = (validStandalone && !persisted.isAwake) || shouldMonitorForNight
                val remainingMs = (persisted.monitorResumeAtMillis - nowMillis).coerceAtLeast(0L)
                val remainingMins = ((remainingMs + 59_999L) / 60_000L).toInt()
                val effectiveDeadline = when {
                    validStandalone && validLucid -> when {
                        persisted.standaloneEndAtMillis > 0L && finalDeadlineMillis > 0L ->
                            minOf(persisted.standaloneEndAtMillis, finalDeadlineMillis)
                        persisted.standaloneEndAtMillis > 0L -> persisted.standaloneEndAtMillis
                        else -> finalDeadlineMillis
                    }
                    validStandalone -> persisted.standaloneEndAtMillis
                    else -> finalDeadlineMillis
                }
                decision = RestoreDecision(
                    shouldStartMonitor = shouldMonitor,
                    remainingDelayMinutes = remainingMins,
                    finalDeadlineMillis = effectiveDeadline,
                    isStandalone = validStandalone && !validLucid
                )
                val restored = persisted.copy(
                    owner = if (shouldMonitor) MicOwner.MONITOR else MicOwner.IDLE,
                    previousOwnerBeforeManual = MicOwner.IDLE,
                    nightInProgress = validLucid,
                    standaloneMonitorActive = validStandalone,
                    standaloneEndAtMillis = if (validStandalone) persisted.standaloneEndAtMillis else 0L,
                    monitorEnabledForNight = validLucid && monitorConfigEnabled,
                    finalDeadlineMillis = if (validLucid) finalDeadlineMillis else 0L,
                    alarmActive = false,
                    manualRecordingActive = false,
                    externalMicBusy = false,
                    audioFocusLost = false
                )
                restored.copy(pauseReason = computePauseReason(restored, nowMillis))
            }
        }
        return decision
    }

    data class RestoreDecision(
        val shouldStartMonitor: Boolean,
        val remainingDelayMinutes: Int = 0,
        val finalDeadlineMillis: Long = 0L,
        val isStandalone: Boolean = false
    )

    private fun computePauseReason(
        state: MicCoordinatorState,
        nowMillis: Long
    ): MonitorPauseReason {
        return when {
            state.alarmActive || state.owner == MicOwner.ALARMA -> MonitorPauseReason.ALARM
            state.manualRecordingActive || state.owner == MicOwner.GRABACION_MANUAL ->
                MonitorPauseReason.MANUAL_RECORDING
            state.externalMicBusy -> MonitorPauseReason.EXTERNAL_MIC
            state.audioFocusLost -> MonitorPauseReason.AUDIO_FOCUS
            state.meditationPlaying || state.voiceGuideSpeaking -> MonitorPauseReason.APP_PLAYBACK
            state.isAwake -> MonitorPauseReason.AWAKE
            state.monitorResumeAtMillis > nowMillis -> MonitorPauseReason.DELAY
            else -> MonitorPauseReason.NONE
        }
    }

    private fun updateState(
        transform: (MicCoordinatorState) -> MicCoordinatorState
    ): MicCoordinatorState {
        synchronized(lock) {
            val prev = _state.value
            val next = transform(prev)
            if (next != prev) {
                _state.value = next
                store.save(next)
            }
            return next
        }
    }

    private fun notifyInterruptManualForAlarm() {
        _events.tryEmit(MicCoordinatorEvent.SaveManualRecordingForAlarm)
        alarmInterruptListeners.forEach { listener ->
            runCatching { listener() }
        }
    }

    private fun notifyDiscardMonitor(reason: MonitorPauseReason) {
        _events.tryEmit(MicCoordinatorEvent.DiscardMonitorCapture(reason))
        discardMonitorListeners.forEach { listener ->
            runCatching { listener(reason) }
        }
    }

    companion object {
        const val APP_AUDIO_GRACE_TAIL_MS = 2_500L

        @Volatile
        private var INSTANCE: MicrophoneCoordinator? = null
        @Volatile
        private var INSTANCE_APP_CONTEXT: java.lang.ref.WeakReference<Context>? = null

        fun getInstance(context: Context): MicrophoneCoordinator {
            val appContext = context.applicationContext
            val existing = INSTANCE
            if (existing != null && INSTANCE_APP_CONTEXT?.get() === appContext) {
                return existing
            }
            return synchronized(this) {
                val doubleCheck = INSTANCE
                if (doubleCheck != null && INSTANCE_APP_CONTEXT?.get() === appContext) {
                    doubleCheck
                } else {
                    MicrophoneCoordinator(
                        store = SharedPrefsMicStateStore(appContext)
                    ).also {
                        INSTANCE = it
                        INSTANCE_APP_CONTEXT = java.lang.ref.WeakReference(appContext)
                    }
                }
            }
        }

        fun resetForTest(store: MicStateStore = InMemoryMicStateStore()): MicrophoneCoordinator {
            return synchronized(this) {
                INSTANCE_APP_CONTEXT = null
                MicrophoneCoordinator(store).also { INSTANCE = it }
            }
        }
    }
}
