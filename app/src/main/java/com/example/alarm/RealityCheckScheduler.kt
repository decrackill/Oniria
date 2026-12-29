package com.example.alarm

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.preferences.RealityCheckRepository
import com.example.domain.model.RealityCheckChallenge
import com.example.domain.model.RealityCheckConfig
import com.example.domain.model.RealityCheckPlanner

class RealityCheckScheduler(private val context: Context) {

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    suspend fun syncTodayScheduleAndAlarms(
        repository: RealityCheckRepository,
        forceRegenerate: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): List<Long> {
        val config = repository.getConfig()
        if (!config.enabled) {
            cancelAllScheduledAlarms()
            repository.clearTodaySchedule()
            return emptyList()
        }

        val todayKey = RealityCheckPlanner.dayIdentifier(nowMillis)
        val existing = if (forceRegenerate) null else repository.getScheduleForDayIfPresent(todayKey)
        val schedule = if (!existing.isNullOrEmpty()) {
            existing
        } else {
            val generated = RealityCheckPlanner.generateDailySchedule(
                dayReferenceMillis = nowMillis,
                config = config
            )
            repository.saveTodaySchedule(todayKey, generated)
            generated
        }

        scheduleTodayAlarms(schedule, nowMillis)
        scheduleMidnightRollover(nowMillis)
        return schedule
    }

    fun scheduleTodayAlarms(
        triggerTimesMillis: List<Long>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val manager = alarmManager ?: return
        cancelSlotAlarms(manager)

        triggerTimesMillis
            .filter { it > nowMillis + 1_000L }
            .take(MAX_ALARM_SLOTS)
            .forEachIndexed { index, triggerAt ->
                val pending = createReminderPendingIntent(slotIndex = index, triggerAtMillis = triggerAt)
                scheduleExactOrAllowWhileIdle(manager, triggerAt, pending)
            }
    }

    fun scheduleMidnightRollover(nowMillis: Long = System.currentTimeMillis()) {
        val manager = alarmManager ?: return
        val nextMidnight = RealityCheckPlanner.computeNextMidnightMillis(nowMillis)
        val pending = createMidnightPendingIntent()
        scheduleExactOrAllowWhileIdle(manager, nextMidnight, pending)
    }

    fun cancelAllScheduledAlarms() {
        val manager = alarmManager ?: return
        cancelSlotAlarms(manager)
        val midnight = createMidnightPendingIntent()
        manager.cancel(midnight)
        midnight.cancel()
    }

    private fun cancelSlotAlarms(manager: AlarmManager) {
        for (slot in 0 until MAX_ALARM_SLOTS) {
            val pending = createReminderPendingIntent(slotIndex = slot, triggerAtMillis = 0L)
            manager.cancel(pending)
            pending.cancel()
        }
    }

    private fun scheduleExactOrAllowWhileIdle(
        manager: AlarmManager,
        triggerAtMillis: Long,
        operation: PendingIntent
    ) {
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.canScheduleExactAlarms()
        } else {
            true
        }
        runCatching {
            if (canExact) {
                manager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    operation
                )
            } else {
                manager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    operation
                )
            }
        }.onFailure {
            runCatching {
                manager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    operation
                )
            }
        }
    }

    private fun createReminderPendingIntent(slotIndex: Int, triggerAtMillis: Long): PendingIntent {
        val intent = Intent(context, RealityCheckReceiver::class.java).apply {
            action = ACTION_REALITY_CHECK_TRIGGER
            putExtra(EXTRA_SLOT_INDEX, slotIndex)
            putExtra(EXTRA_SCHEDULED_AT, triggerAtMillis)
        }
        return PendingIntent.getBroadcast(
            context,
            BASE_SLOT_REQUEST_CODE + slotIndex,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createMidnightPendingIntent(): PendingIntent {
        val intent = Intent(context, RealityCheckReceiver::class.java).apply {
            action = ACTION_REALITY_CHECK_MIDNIGHT
        }
        return PendingIntent.getBroadcast(
            context,
            MIDNIGHT_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_REALITY_CHECK_TRIGGER = "com.example.action.REALITY_CHECK_TRIGGER"
        const val ACTION_REALITY_CHECK_MIDNIGHT = "com.example.action.REALITY_CHECK_MIDNIGHT"

        const val EXTRA_OPEN_REALITY_CHECK = "extra_open_reality_check"
        const val EXTRA_CHALLENGE_ID = "extra_reality_challenge_id"
        const val EXTRA_CHALLENGE_TEXT = "extra_reality_challenge_text"
        const val EXTRA_SCHEDULED_AT = "extra_reality_scheduled_at"
        const val EXTRA_SLOT_INDEX = "extra_reality_slot_index"

        const val CHANNEL_ID = "oniria_reality_checks_v1"
        const val NOTIFICATION_ID = 7801

        private const val MAX_ALARM_SLOTS = RealityCheckConfig.MAX_DAILY_COUNT
        private const val BASE_SLOT_REQUEST_CODE = 5100
        private const val MIDNIGHT_REQUEST_CODE = 5199
        private const val CONTENT_INTENT_REQUEST_CODE = 5201

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return

            val channel = NotificationChannel(
                CHANNEL_ID,
                "Pruebas de realidad",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Recordatorios diurnos para practicar conciencia y lucidez onírica."
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                setBypassDnd(false)
            }
            manager.createNotificationChannel(channel)
        }

        fun isDndRestricted(context: Context): Boolean {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return false
            val filter = manager.currentInterruptionFilter
            return filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
                filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        }

        fun buildChallengeNotification(
            context: Context,
            challenge: RealityCheckChallenge,
            scheduledAtMillis: Long
        ): Notification {
            ensureNotificationChannel(context)
            val tapIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_REALITY_CHECK, true)
                putExtra(EXTRA_CHALLENGE_ID, challenge.id)
                putExtra(EXTRA_CHALLENGE_TEXT, challenge.text)
                putExtra(EXTRA_SCHEDULED_AT, scheduledAtMillis)
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                CONTENT_INTENT_REQUEST_CODE,
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Prueba de realidad")
                .setContentText(challenge.text)
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText("${challenge.text}\n\nToca para confirmar si estabas atento o en piloto automático.")
                )
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(contentPendingIntent)
                .build()
        }
    }
}
