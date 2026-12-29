package com.example.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.domain.model.LucidNightConfig
import com.example.domain.model.LucidNightPlanner
import com.example.domain.model.LucidNightSession
import com.example.ui.lucid.LucidAlarmActivity
import com.example.ui.util.formatTimeOnly

object LucidAlarmNotificationHelper {

    const val CHANNEL_ID = "oniria_lucid_alarm_v1"
    const val NOTIFICATION_ID = 7701

    private const val FULL_SCREEN_REQUEST_CODE = 4501
    private const val ACTION_STOP_REQUEST_CODE = 4502

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "Alarmas de Noche lúcida",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Despertares suaves para la técnica MILD de sueños lúcidos."
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
            setBypassDnd(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun buildAlarmNotification(
        context: Context,
        session: LucidNightSession
    ): Notification {
        ensureChannel(context)

        val fullScreenIntent = Intent(context, LucidAlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            FULL_SCREEN_REQUEST_CODE,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val finishIntent = Intent(context, LucidAlarmService::class.java).apply {
            action = LucidAlarmService.ACTION_FINISH_NIGHT
        }
        val finishPendingIntent = PendingIntent.getService(
            context,
            ACTION_STOP_REQUEST_CODE,
            finishIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmLabel = LucidNightPlanner.alarmLabel(
            wakeupIndex = session.currentWakeupIndex,
            isFinalAlarm = session.isFinalAlarm
        )
        val title = when {
            session.isFinalAlarm -> "$alarmLabel · Noche lúcida"
            session.isSnoozed -> "Alarma pospuesta · $alarmLabel"
            else -> "$alarmLabel · Noche lúcida"
        }

        val timeText = if (session.nextAlarmAtMillis > 0L) {
            "(${formatTimeOnly(session.nextAlarmAtMillis)}) "
        } else {
            ""
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText("$timeText${LucidNightConfig.MILD_AFFIRMATION}")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("$timeText«${LucidNightConfig.MILD_AFFIRMATION}»")
            )
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .addAction(
                R.mipmap.ic_launcher,
                "Terminar noche",
                finishPendingIntent
            )
            .build()
    }
}
