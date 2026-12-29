package com.example.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.OniriaApplication
import com.example.data.preferences.LucidNightRepository
import com.example.domain.model.LucidNightPlanner
import com.example.sleep.SleepSoundMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class LucidBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                restoreActiveAlarm(context)
                restoreRealityChecks(context)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val MISSED_ALARM_GRACE_MS = 15 * 60_000L

        private val SUPPORTED_ACTIONS = buildSet {
            add(Intent.ACTION_BOOT_COMPLETED)
            add(Intent.ACTION_MY_PACKAGE_REPLACED)
            add(Intent.ACTION_TIME_CHANGED)
            add(Intent.ACTION_TIMEZONE_CHANGED)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                add(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)
            }
        }

        suspend fun restoreRealityChecks(
            context: Context,
            nowMillis: Long = System.currentTimeMillis()
        ): List<Long> {
            val app = context.applicationContext as? OniriaApplication
            val realityRepository = app?.container?.realityCheckRepository
                ?: com.example.data.preferences.RealityCheckRepository(
                    context.applicationContext,
                    com.example.data.local.DreamDatabase
                        .getInstance(context.applicationContext)
                        .realityCheckDao()
                )
            val scheduler = app?.container?.realityCheckScheduler
                ?: RealityCheckScheduler(context.applicationContext)
            return scheduler.syncTodayScheduleAndAlarms(
                repository = realityRepository,
                forceRegenerate = false,
                nowMillis = nowMillis
            )
        }

        suspend fun restoreActiveAlarm(
            context: Context,
            nowMillis: Long = System.currentTimeMillis()
        ) {
            val app = context.applicationContext as? OniriaApplication
            val repository: LucidNightRepository = app?.container?.lucidNightRepository
                ?: LucidNightRepository(context.applicationContext)
            val scheduler: LucidAlarmScheduler = app?.container?.lucidAlarmScheduler
                ?: LucidAlarmScheduler(context.applicationContext)
            val coordinator = app?.container?.microphoneCoordinator
                ?: com.example.sleep.MicrophoneCoordinator.getInstance(context.applicationContext)
            val autoStartWithLucid = app?.container?.sleepSoundRepository?.getConfig()?.autoStartWithLucidNight ?: false
            val coordState = coordinator.currentState()
            val session = repository.getSession()

            if (!session.isActive || session.nextAlarmAtMillis <= 0L) {
                val decision = coordinator.restoreAfterRestart(
                    lucidSessionActive = false,
                    monitorConfigEnabled = false,
                    finalDeadlineMillis = 0L,
                    nowMillis = nowMillis
                )
                if (decision.shouldStartMonitor && SleepSoundMonitorService.hasMicrophonePermission(context)) {
                    SleepSoundMonitorService.startMonitor(
                        context = context,
                        delayMinutes = decision.remainingDelayMinutes,
                        finalDeadlineMillis = decision.finalDeadlineMillis,
                        isStandalone = true
                    )
                } else if (!coordState.standaloneMonitorActive) {
                    SleepSoundMonitorService.stopMonitor(context, stopStandalone = false)
                }
                return
            }

            if (session.nextAlarmAtMillis > nowMillis) {
                scheduler.scheduleAlarmClock(session.nextAlarmAtMillis)
                val decision = coordinator.restoreAfterRestart(
                    lucidSessionActive = true,
                    monitorConfigEnabled = autoStartWithLucid,
                    finalDeadlineMillis = session.finalDeadlineMillis,
                    nowMillis = nowMillis
                )
                if (decision.shouldStartMonitor && SleepSoundMonitorService.hasMicrophonePermission(context)) {
                    SleepSoundMonitorService.startMonitor(
                        context = context,
                        delayMinutes = decision.remainingDelayMinutes,
                        finalDeadlineMillis = decision.finalDeadlineMillis,
                        isStandalone = decision.isStandalone
                    )
                }
            } else {
                val overdueMillis = nowMillis - session.nextAlarmAtMillis
                if (overdueMillis <= MISSED_ALARM_GRACE_MS) {
                    val serviceIntent = Intent(context, LucidAlarmService::class.java).apply {
                        action = LucidAlarmService.ACTION_START_RINGING
                    }
                    runCatching {
                        ContextCompat.startForegroundService(context, serviceIntent)
                    }
                } else {
                    val nextSession = LucidNightPlanner.scheduleBackToSleep(session, nowMillis)
                    if (nextSession != null && nextSession.nextAlarmAtMillis > nowMillis) {
                        repository.saveSession(nextSession)
                        scheduler.scheduleAlarmClock(nextSession.nextAlarmAtMillis)
                        val decision = coordinator.restoreAfterRestart(
                            lucidSessionActive = true,
                            monitorConfigEnabled = autoStartWithLucid,
                            finalDeadlineMillis = nextSession.finalDeadlineMillis,
                            nowMillis = nowMillis
                        )
                        if (decision.shouldStartMonitor && SleepSoundMonitorService.hasMicrophonePermission(context)) {
                            SleepSoundMonitorService.startMonitor(
                                context = context,
                                delayMinutes = decision.remainingDelayMinutes,
                                finalDeadlineMillis = decision.finalDeadlineMillis,
                                isStandalone = decision.isStandalone
                            )
                        }
                    } else {
                        repository.clearSession()
                        val decision = coordinator.restoreAfterRestart(
                            lucidSessionActive = false,
                            monitorConfigEnabled = false,
                            finalDeadlineMillis = 0L,
                            nowMillis = nowMillis
                        )
                        if (decision.shouldStartMonitor && SleepSoundMonitorService.hasMicrophonePermission(context)) {
                            SleepSoundMonitorService.startMonitor(
                                context = context,
                                delayMinutes = decision.remainingDelayMinutes,
                                finalDeadlineMillis = decision.finalDeadlineMillis,
                                isStandalone = true
                            )
                        } else {
                            SleepSoundMonitorService.stopMonitor(context, stopStandalone = false)
                        }
                    }
                }
            }
        }
    }
}
