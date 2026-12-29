package com.example.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import com.example.MainActivity

sealed interface AlarmScheduleResult {
    data class Scheduled(val triggerAtMillis: Long) : AlarmScheduleResult
    data object ExactAlarmPermissionMissing : AlarmScheduleResult
    data class Failed(val reason: String) : AlarmScheduleResult
}

class LucidAlarmScheduler(private val context: Context) {

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    private val notificationManager: NotificationManager?
        get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    fun canScheduleExactAlarms(): Boolean {
        val manager = alarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun canUseFullScreenIntent(): Boolean {
        val manager = notificationManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            manager.canUseFullScreenIntent()
        } else {
            true
        }
    }

    fun scheduleAlarmClock(triggerAtMillis: Long): AlarmScheduleResult {
        val manager = alarmManager
            ?: return AlarmScheduleResult.Failed("AlarmManager no disponible en este dispositivo.")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) {
            return AlarmScheduleResult.ExactAlarmPermissionMissing
        }

        val showIntent = PendingIntent.getActivity(
            context,
            SHOW_INTENT_REQUEST_CODE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_LUCID_NIGHT, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmOperation = createAlarmPendingIntent()
        return runCatching {
            val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
            manager.setAlarmClock(info, alarmOperation)
            AlarmScheduleResult.Scheduled(triggerAtMillis)
        }.getOrElse { error ->
            if (error is SecurityException) {
                AlarmScheduleResult.ExactAlarmPermissionMissing
            } else {
                AlarmScheduleResult.Failed(error.message ?: "No se pudo programar la alarma.")
            }
        }
    }

    fun cancelScheduledAlarm() {
        val manager = alarmManager ?: return
        val operation = createAlarmPendingIntent()
        manager.cancel(operation)
        operation.cancel()
    }

    private fun createAlarmPendingIntent(): PendingIntent {
        val intent = Intent(context, LucidAlarmReceiver::class.java).apply {
            action = ACTION_LUCID_ALARM_TRIGGER
        }
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_LUCID_ALARM_TRIGGER = "com.example.action.LUCID_ALARM_TRIGGER"
        const val EXTRA_OPEN_LUCID_NIGHT = "extra_open_lucid_night"
        const val EXTRA_OPEN_NEW_DREAM = "extra_open_new_dream"

        private const val ALARM_REQUEST_CODE = 4401
        private const val SHOW_INTENT_REQUEST_CODE = 4402

        fun createExactAlarmSettingsIntent(context: Context): Intent {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    "package:${context.packageName}".toUri()
                )
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = "package:${context.packageName}".toUri()
                }
            }
        }

        fun createFullScreenSettingsIntent(context: Context): Intent {
            return when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                    Intent(
                        Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        "package:${context.packageName}".toUri()
                    )
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                }
                else -> {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = "package:${context.packageName}".toUri()
                    }
                }
            }
        }
    }
}
