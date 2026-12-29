package com.example.alarm

import android.Manifest
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.OniriaApplication
import com.example.data.local.DreamDatabase
import com.example.data.preferences.LucidNightRepository
import com.example.data.preferences.RealityCheckRepository
import com.example.domain.model.PendingRealityCheckPrompt
import com.example.domain.model.RealityCheckChallenge
import com.example.domain.model.RealityCheckPlanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class RealityCheckReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (
            action != RealityCheckScheduler.ACTION_REALITY_CHECK_TRIGGER &&
            action != RealityCheckScheduler.ACTION_REALITY_CHECK_MIDNIGHT
        ) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                handleAction(
                    context = context.applicationContext,
                    action = action,
                    scheduledAtMillis = intent.getLongExtra(
                        RealityCheckScheduler.EXTRA_SCHEDULED_AT,
                        System.currentTimeMillis()
                    )
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        suspend fun handleAction(
            context: Context,
            action: String,
            scheduledAtMillis: Long = System.currentTimeMillis(),
            nowMillis: Long = System.currentTimeMillis()
        ): RealityCheckChallenge? {
            val app = context.applicationContext as? OniriaApplication
            val realityRepo = app?.container?.realityCheckRepository
                ?: RealityCheckRepository(
                    context.applicationContext,
                    DreamDatabase.getInstance(context.applicationContext).realityCheckDao()
                )
            val lucidRepo = app?.container?.lucidNightRepository
                ?: LucidNightRepository(context.applicationContext)
            val scheduler = app?.container?.realityCheckScheduler
                ?: RealityCheckScheduler(context.applicationContext)

            if (action == RealityCheckScheduler.ACTION_REALITY_CHECK_MIDNIGHT) {
                scheduler.syncTodayScheduleAndAlarms(
                    repository = realityRepo,
                    forceRegenerate = true,
                    nowMillis = nowMillis
                )
                return null
            }

            val config = realityRepo.getConfig()
            val lucidSession = lucidRepo.getSession()
            val dndRestricted = RealityCheckScheduler.isDndRestricted(context)

            if (RealityCheckPlanner.shouldSuppressReminder(lucidSession, config, dndRestricted)) {
                return null
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val hasPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasPerm) return null
            }

            val challenge = realityRepo.pickAndRecordNextChallenge()
            realityRepo.savePendingPrompt(
                PendingRealityCheckPrompt(
                    challengeId = challenge.id,
                    challengeText = challenge.text,
                    scheduledAtMillis = scheduledAtMillis
                )
            )

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val notification = RealityCheckScheduler.buildChallengeNotification(
                context = context,
                challenge = challenge,
                scheduledAtMillis = scheduledAtMillis
            )
            nm?.notify(RealityCheckScheduler.NOTIFICATION_ID, notification)
            return challenge
        }
    }
}
