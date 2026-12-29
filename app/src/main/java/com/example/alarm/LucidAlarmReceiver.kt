package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.ContextCompat

class LucidAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != LucidAlarmScheduler.ACTION_LUCID_ALARM_TRIGGER) return

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "oniria:LucidAlarmReceiverWakeLock"
        )?.apply {
            setReferenceCounted(false)
            acquire(15_000L)
        }

        val serviceIntent = Intent(context, LucidAlarmService::class.java).apply {
            action = LucidAlarmService.ACTION_START_RINGING
        }
        runCatching {
            ContextCompat.startForegroundService(context, serviceIntent)
        }

        if (wakeLock?.isHeld == true) {
            // Keep briefly so service enters onStartCommand smoothly if device was deep-sleeping;
            // auto-expires at 15s max if not released earlier.
            runCatching { wakeLock.release() }
        }
    }
}
