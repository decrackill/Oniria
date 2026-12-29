package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.example.MainActivity
import com.example.R
import com.example.sleep.MonitorPauseReason
import com.example.sleep.SleepSoundMonitorService
import com.example.ui.util.formatTimeOnly

/**
 * Lightweight, synchronous cache storing ONLY non-sensitive scheduling status
 * (never dream content) so [OniriaQuickWidgetProvider] renders live status without
 * touching Room or DataStore on the main thread.
 */
object WidgetStatusCache {
    private const val PREFS_NAME = "oniria_widget_status"
    private const val KEY_NEXT_ALARM_MILLIS = "next_alarm_at_millis"
    private const val KEY_LUCID_ACTIVE = "lucid_session_active"

    fun saveLucidAlarmStatus(context: Context, isActive: Boolean, nextAlarmAtMillis: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_LUCID_ACTIVE, isActive)
            putLong(KEY_NEXT_ALARM_MILLIS, if (isActive && nextAlarmAtMillis > 0L) nextAlarmAtMillis else 0L)
        }
    }

    fun getNextAlarmMillis(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_LUCID_ACTIVE, false)) return 0L
        return prefs.getLong(KEY_NEXT_ALARM_MILLIS, 0L)
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            clear()
        }
    }
}

enum class WidgetSizeBucket(val layoutResId: Int) {
    COMPACT_2X1(R.layout.widget_oniria_2x1),
    STRIP_4X1(R.layout.widget_oniria_4x1),
    STANDARD_4X2(R.layout.widget_oniria_quick),
    EXPANDED_4X3(R.layout.widget_oniria_4x3)
}

/**
 * Privacy-preserving responsive home-screen widget supporting:
 * - 2x1: icon-only "Anotar sueño" and "Dictar sueño"
 * - 3x1 / 4x1: 4 icons with short single-line labels (Anotar, Dictar, Noche, Meditar)
 * - 4x2 (default): 2x2 grid with icon + text, plus full-width Monitor toggle row
 * - 4x3+: 4x2 controls plus live status strip (next alarm + monitor state)
 *
 * Intentionally never queries the dreams database and displays zero dream content.
 */
class OniriaQuickWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { widgetId ->
            val options = appWidgetManager.getAppWidgetOptions(widgetId)
            appWidgetManager.updateAppWidget(
                widgetId,
                buildResponsiveRemoteViews(context, options)
            )
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        appWidgetManager.updateAppWidget(
            appWidgetId,
            buildResponsiveRemoteViews(context, newOptions)
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_TOGGLE_SOUND_MONITOR) {
            if (SleepSoundMonitorService.hasMicrophonePermission(context)) {
                SleepSoundMonitorService.toggleStandaloneMonitor(context)
                updateAllWidgets(context)
            } else {
                val launchIntent = buildActionIntent(context, ACTION_WIDGET_SOUND_MONITOR)
                runCatching { context.startActivity(launchIntent) }
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_WRITE_DREAM = "com.example.widget.ACTION_WRITE_DREAM"
        const val ACTION_WIDGET_DICTATE_DREAM = "com.example.widget.ACTION_DICTATE_DREAM"
        const val ACTION_WIDGET_LUCID_NIGHT = "com.example.widget.ACTION_LUCID_NIGHT"
        const val ACTION_WIDGET_MEDITATE = "com.example.widget.ACTION_MEDITATE"
        const val ACTION_WIDGET_SOUND_MONITOR = "com.example.widget.ACTION_SOUND_MONITOR"
        const val ACTION_WIDGET_TOGGLE_SOUND_MONITOR = "com.example.widget.ACTION_TOGGLE_SOUND_MONITOR"
        const val EXTRA_WIDGET_ACTION = "extra_widget_action"
        const val EXTRA_WIDGET_LAUNCH = "extra_widget_launch"

        private const val REQUEST_WRITE = 9101
        private const val REQUEST_DICTATE = 9102
        private const val REQUEST_LUCID_NIGHT = 9103
        private const val REQUEST_MEDITATE = 9104
        private const val REQUEST_TOGGLE_MONITOR = 9105

        const val WIDTH_BREAKPOINT_STRIP_DP = 180
        const val HEIGHT_BREAKPOINT_4X2_DP = 140
        const val HEIGHT_BREAKPOINT_4X3_DP = 240

        fun resolveBucket(widthDp: Int, heightDp: Int): WidgetSizeBucket {
            return when {
                widthDp < WIDTH_BREAKPOINT_STRIP_DP -> WidgetSizeBucket.COMPACT_2X1
                heightDp < HEIGHT_BREAKPOINT_4X2_DP -> WidgetSizeBucket.STRIP_4X1
                heightDp < HEIGHT_BREAKPOINT_4X3_DP -> WidgetSizeBucket.STANDARD_4X2
                else -> WidgetSizeBucket.EXPANDED_4X3
            }
        }

        fun updateAllWidgets(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val component = ComponentName(context, OniriaQuickWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                ids.forEach { id ->
                    val options = manager.getAppWidgetOptions(id)
                    manager.updateAppWidget(id, buildResponsiveRemoteViews(context, options))
                }
            }
        }

        fun buildActionIntent(context: Context, action: String): Intent {
            return Intent(context, MainActivity::class.java).apply {
                this.action = action
                putExtra(EXTRA_WIDGET_ACTION, action)
                putExtra(EXTRA_WIDGET_LAUNCH, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        }

        fun buildResponsiveRemoteViews(context: Context, options: Bundle?): RemoteViews {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val sizes = mapOf(
                    SizeF(128f, 64f) to buildForBucket(context, WidgetSizeBucket.COMPACT_2X1),
                    SizeF(180f, 64f) to buildForBucket(context, WidgetSizeBucket.STRIP_4X1),
                    SizeF(250f, 140f) to buildForBucket(context, WidgetSizeBucket.STANDARD_4X2),
                    SizeF(250f, 240f) to buildForBucket(context, WidgetSizeBucket.EXPANDED_4X3)
                )
                return RemoteViews(sizes)
            }
            val minWidth = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) ?: 250
            val minHeight = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140) ?: 140
            return buildRemoteViewsForSize(context, minWidth, minHeight)
        }

        fun buildRemoteViewsForSize(
            context: Context,
            widthDp: Int,
            heightDp: Int
        ): RemoteViews {
            return buildForBucket(context, resolveBucket(widthDp, heightDp))
        }

        /**
         * Returns the default 4x2 RemoteViews representation.
         */
        fun buildRemoteViews(context: Context): RemoteViews {
            return buildForBucket(context, WidgetSizeBucket.STANDARD_4X2)
        }

        fun buildForBucket(
            context: Context,
            bucket: WidgetSizeBucket,
            isMonitorActiveOverride: Boolean? = null,
            monitorStatusLabelOverride: String? = null,
            nextAlarmMillisOverride: Long? = null
        ): RemoteViews {
            val views = RemoteViews(context.packageName, bucket.layoutResId)
            val runtime = SleepSoundMonitorService.runtimeState.value
            val isMonitorActive = isMonitorActiveOverride ?: runtime.isServiceRunning
            val rawStatusLabel = monitorStatusLabelOverride ?: runtime.coordinatorPauseLabel
            val monitorStatusLabel = rawStatusLabel.ifBlank { MonitorPauseReason.NONE.notificationText }
            val nextAlarmMillis = nextAlarmMillisOverride ?: WidgetStatusCache.getNextAlarmMillis(context)

            // Common actions available on every layout
            views.setOnClickPendingIntent(
                R.id.widget_btn_write_dream,
                PendingIntent.getActivity(
                    context,
                    REQUEST_WRITE,
                    buildActionIntent(context, ACTION_WIDGET_WRITE_DREAM),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_dictate_dream,
                PendingIntent.getActivity(
                    context,
                    REQUEST_DICTATE,
                    buildActionIntent(context, ACTION_WIDGET_DICTATE_DREAM),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            if (bucket == WidgetSizeBucket.COMPACT_2X1) {
                return views
            }

            // 3x1/4x1, 4x2, and 4x3+ include Lucid Night and Meditate
            views.setOnClickPendingIntent(
                R.id.widget_btn_lucid_night,
                PendingIntent.getActivity(
                    context,
                    REQUEST_LUCID_NIGHT,
                    buildActionIntent(context, ACTION_WIDGET_LUCID_NIGHT),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_meditate,
                PendingIntent.getActivity(
                    context,
                    REQUEST_MEDITATE,
                    buildActionIntent(context, ACTION_WIDGET_MEDITATE),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            if (bucket == WidgetSizeBucket.STRIP_4X1) {
                return views
            }

            // 4x2 and 4x3+ include the Sound Monitor toggle button
            val monitorButtonLabel = if (isMonitorActive) {
                if (monitorStatusLabel == MonitorPauseReason.NONE.notificationText) {
                    context.getString(R.string.widget_sound_monitor_active)
                } else {
                    "$monitorStatusLabel · Detener"
                }
            } else {
                context.getString(R.string.widget_sound_monitor)
            }
            views.setTextViewText(R.id.widget_sound_monitor_label, monitorButtonLabel)
            views.setContentDescription(R.id.widget_btn_sound_monitor, monitorButtonLabel)
            views.setInt(
                R.id.widget_btn_sound_monitor,
                "setBackgroundResource",
                if (isMonitorActive) R.drawable.bg_widget_monitor_active_tile else R.drawable.bg_widget_action_tile
            )
            views.setImageViewResource(
                R.id.widget_sound_monitor_icon,
                if (isMonitorActive) R.drawable.ic_widget_sound_monitor_active else R.drawable.ic_widget_sound_monitor
            )
            val monitorTextColor = ContextCompat.getColor(
                context,
                if (isMonitorActive) R.color.widget_monitor_active_text else R.color.widget_text_primary
            )
            views.setTextColor(R.id.widget_sound_monitor_label, monitorTextColor)

            val toggleBroadcastIntent = Intent(context, OniriaQuickWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_TOGGLE_SOUND_MONITOR
            }
            views.setOnClickPendingIntent(
                R.id.widget_btn_sound_monitor,
                PendingIntent.getBroadcast(
                    context,
                    REQUEST_TOGGLE_MONITOR,
                    toggleBroadcastIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            if (bucket == WidgetSizeBucket.EXPANDED_4X3) {
                val alarmText = if (nextAlarmMillis > 0L) {
                    context.getString(R.string.widget_status_alarm_format, formatTimeOnly(nextAlarmMillis))
                } else {
                    context.getString(R.string.widget_status_alarm_none)
                }
                val monitorStatusText = if (isMonitorActive) {
                    context.getString(R.string.widget_status_monitor_format, monitorStatusLabel)
                } else {
                    context.getString(R.string.widget_status_monitor_off)
                }
                views.setTextViewText(R.id.widget_status_alarm, alarmText)
                views.setTextViewText(R.id.widget_status_monitor, monitorStatusText)
                views.setImageViewResource(
                    R.id.widget_status_monitor_icon,
                    if (isMonitorActive) R.drawable.ic_widget_sound_monitor_active else R.drawable.ic_widget_sound_monitor
                )
                val statusMonitorColor = ContextCompat.getColor(
                    context,
                    if (isMonitorActive) R.color.widget_icon_cyan else R.color.widget_text_secondary
                )
                views.setTextColor(R.id.widget_status_monitor, statusMonitorColor)
            }

            return views
        }
    }
}
