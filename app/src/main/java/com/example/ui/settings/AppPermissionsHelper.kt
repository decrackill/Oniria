package com.example.ui.settings

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.example.alarm.LucidAlarmScheduler

data class AppPermissionsStatus(
    val notificationsGranted: Boolean,
    val microphoneGranted: Boolean,
    val exactAlarmGranted: Boolean,
    val fullScreenGranted: Boolean,
    val unrestrictedBatteryGranted: Boolean
)

object AppPermissionsHelper {

    fun checkStatus(context: Context): AppPermissionsStatus {
        val notificationsGranted = isNotificationsGranted(context)
        val microphoneGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val scheduler = LucidAlarmScheduler(context)
        val exactAlarmGranted = scheduler.canScheduleExactAlarms()
        val fullScreenGranted = scheduler.canUseFullScreenIntent()
        val unrestrictedBatteryGranted = isIgnoringBatteryOptimizations(context)

        return AppPermissionsStatus(
            notificationsGranted = notificationsGranted,
            microphoneGranted = microphoneGranted,
            exactAlarmGranted = exactAlarmGranted,
            fullScreenGranted = fullScreenGranted,
            unrestrictedBatteryGranted = unrestrictedBatteryGranted
        )
    }

    fun isNotificationsGranted(context: Context): Boolean {
        val runtimeGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        val systemEnabled = (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
            ?.areNotificationsEnabled() ?: true
        return runtimeGranted && systemEnabled
    }

    fun hasRuntimeNotificationPermission(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun createNotificationSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            createAppDetailsSettingsIntent(context)
        }
    }

    fun createAppDetailsSettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = "package:${context.packageName}".toUri()
        }
    }

    fun createBatteryOptimizationSettingsIntent(): Intent {
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    }

    fun launchSettingsSafely(context: Context, primaryIntent: Intent) {
        val launched = runCatching {
            primaryIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(primaryIntent)
        }.isSuccess
        if (!launched) {
            runCatching {
                context.startActivity(
                    createAppDetailsSettingsIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
}
