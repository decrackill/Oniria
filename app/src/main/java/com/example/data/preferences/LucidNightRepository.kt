package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.LucidNightConfig
import com.example.domain.model.LucidNightSession
import com.example.ui.lucid.LucidNightTab
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.lucidNightDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "oniria_lucid_night"
)

class LucidNightRepository(private val context: Context) {

    private object Keys {
        val SLEEP_LATENCY_MINUTES = intPreferencesKey("sleep_latency_minutes")
        val FIRST_DELAY_MINUTES = intPreferencesKey("first_delay_minutes")
        val MAX_WAKEUPS = intPreferencesKey("max_wakeups")
        val SNOOZE_MINUTES = intPreferencesKey("snooze_minutes")
        val FINAL_WAKE_HOUR = intPreferencesKey("final_wake_hour")
        val FINAL_WAKE_MINUTE = intPreferencesKey("final_wake_minute")

        val SESSION_ACTIVE = booleanPreferencesKey("session_active")
        val SESSION_BED_TIME = longPreferencesKey("session_bed_time")
        val SESSION_WAKEUP_INDEX = intPreferencesKey("session_wakeup_index")
        val SESSION_MAX_WAKEUPS = intPreferencesKey("session_max_wakeups")
        val SESSION_SLEEP_LATENCY = intPreferencesKey("session_sleep_latency")
        val SESSION_FIRST_DELAY = intPreferencesKey("session_first_delay")
        val SESSION_CYCLE_INTERVAL = intPreferencesKey("session_cycle_interval")
        val SESSION_SNOOZE_MINUTES = intPreferencesKey("session_snooze_minutes")
        val SESSION_FINAL_DEADLINE = longPreferencesKey("session_final_deadline")
        val SESSION_NEXT_ALARM = longPreferencesKey("session_next_alarm")
        val SESSION_IS_SNOOZED = booleanPreferencesKey("session_is_snoozed")
        val SESSION_IS_FINAL_ALARM = booleanPreferencesKey("session_is_final_alarm")
        val SESSION_HAS_ALARM_RUNG = booleanPreferencesKey("session_has_alarm_rung")
        val LAST_SELECTED_TAB = stringPreferencesKey("lucid_last_selected_tab")
    }

    val configFlow: Flow<LucidNightConfig> = context.lucidNightDataStore.data.map { prefs ->
        LucidNightConfig(
            sleepLatencyMinutes = prefs[Keys.SLEEP_LATENCY_MINUTES]
                ?: LucidNightConfig.DEFAULT_SLEEP_LATENCY_MINUTES,
            firstDelayMinutes = prefs[Keys.FIRST_DELAY_MINUTES]
                ?: LucidNightConfig.DEFAULT_FIRST_DELAY_MINUTES,
            maxWakeups = (prefs[Keys.MAX_WAKEUPS] ?: LucidNightConfig.DEFAULT_MAX_WAKEUPS)
                .coerceIn(1, 3),
            cycleIntervalMinutes = LucidNightConfig.CYCLE_INTERVAL_MINUTES,
            snoozeMinutes = prefs[Keys.SNOOZE_MINUTES] ?: LucidNightConfig.DEFAULT_SNOOZE_MINUTES,
            finalWakeHour = prefs[Keys.FINAL_WAKE_HOUR] ?: LucidNightConfig.DEFAULT_FINAL_WAKE_HOUR,
            finalWakeMinute = prefs[Keys.FINAL_WAKE_MINUTE]
                ?: LucidNightConfig.DEFAULT_FINAL_WAKE_MINUTE
        )
    }

    val sessionFlow: Flow<LucidNightSession> = context.lucidNightDataStore.data.map { prefs ->
        LucidNightSession(
            isActive = prefs[Keys.SESSION_ACTIVE] ?: false,
            bedTimeMillis = prefs[Keys.SESSION_BED_TIME] ?: 0L,
            currentWakeupIndex = prefs[Keys.SESSION_WAKEUP_INDEX] ?: 1,
            maxWakeups = prefs[Keys.SESSION_MAX_WAKEUPS]
                ?: LucidNightConfig.DEFAULT_MAX_WAKEUPS,
            sleepLatencyMinutes = prefs[Keys.SESSION_SLEEP_LATENCY]
                ?: LucidNightConfig.DEFAULT_SLEEP_LATENCY_MINUTES,
            firstDelayMinutes = prefs[Keys.SESSION_FIRST_DELAY]
                ?: LucidNightConfig.DEFAULT_FIRST_DELAY_MINUTES,
            cycleIntervalMinutes = prefs[Keys.SESSION_CYCLE_INTERVAL]
                ?: LucidNightConfig.CYCLE_INTERVAL_MINUTES,
            snoozeMinutes = prefs[Keys.SESSION_SNOOZE_MINUTES]
                ?: LucidNightConfig.DEFAULT_SNOOZE_MINUTES,
            finalDeadlineMillis = prefs[Keys.SESSION_FINAL_DEADLINE] ?: 0L,
            nextAlarmAtMillis = prefs[Keys.SESSION_NEXT_ALARM] ?: 0L,
            isSnoozed = prefs[Keys.SESSION_IS_SNOOZED] ?: false,
            isFinalAlarm = prefs[Keys.SESSION_IS_FINAL_ALARM] ?: false,
            hasAlarmRung = prefs[Keys.SESSION_HAS_ALARM_RUNG] ?: false
        )
    }

    val lastSelectedTabFlow: Flow<LucidNightTab> = context.lucidNightDataStore.data.map { prefs ->
        prefs[Keys.LAST_SELECTED_TAB]?.let { raw ->
            runCatching { LucidNightTab.valueOf(raw) }.getOrNull()
        } ?: LucidNightTab.NIGHT
    }

    suspend fun getConfig(): LucidNightConfig = configFlow.first()

    suspend fun getSession(): LucidNightSession = sessionFlow.first()

    suspend fun setLastSelectedTab(tab: LucidNightTab) {
        context.lucidNightDataStore.edit { prefs ->
            prefs[Keys.LAST_SELECTED_TAB] = tab.name
        }
    }

    suspend fun updateConfig(transform: (LucidNightConfig) -> LucidNightConfig) {
        context.lucidNightDataStore.edit { prefs ->
            val current = LucidNightConfig(
                sleepLatencyMinutes = prefs[Keys.SLEEP_LATENCY_MINUTES]
                    ?: LucidNightConfig.DEFAULT_SLEEP_LATENCY_MINUTES,
                firstDelayMinutes = prefs[Keys.FIRST_DELAY_MINUTES]
                    ?: LucidNightConfig.DEFAULT_FIRST_DELAY_MINUTES,
                maxWakeups = (prefs[Keys.MAX_WAKEUPS] ?: LucidNightConfig.DEFAULT_MAX_WAKEUPS)
                    .coerceIn(1, 3),
                snoozeMinutes = prefs[Keys.SNOOZE_MINUTES] ?: LucidNightConfig.DEFAULT_SNOOZE_MINUTES,
                finalWakeHour = prefs[Keys.FINAL_WAKE_HOUR] ?: LucidNightConfig.DEFAULT_FINAL_WAKE_HOUR,
                finalWakeMinute = prefs[Keys.FINAL_WAKE_MINUTE]
                    ?: LucidNightConfig.DEFAULT_FINAL_WAKE_MINUTE
            )
            val updated = transform(current)
            prefs[Keys.SLEEP_LATENCY_MINUTES] = updated.sleepLatencyMinutes.coerceIn(0, 120)
            prefs[Keys.FIRST_DELAY_MINUTES] = updated.firstDelayMinutes.coerceIn(30, 540)
            prefs[Keys.MAX_WAKEUPS] = updated.maxWakeups.coerceIn(1, 3)
            prefs[Keys.SNOOZE_MINUTES] = updated.snoozeMinutes.coerceIn(1, 30)
            prefs[Keys.FINAL_WAKE_HOUR] = updated.finalWakeHour.coerceIn(0, 23)
            prefs[Keys.FINAL_WAKE_MINUTE] = updated.finalWakeMinute.coerceIn(0, 59)
        }
    }

    suspend fun saveSession(session: LucidNightSession) {
        context.lucidNightDataStore.edit { prefs ->
            prefs[Keys.SESSION_ACTIVE] = session.isActive
            prefs[Keys.SESSION_BED_TIME] = session.bedTimeMillis
            prefs[Keys.SESSION_WAKEUP_INDEX] = session.currentWakeupIndex
            prefs[Keys.SESSION_MAX_WAKEUPS] = session.maxWakeups
            prefs[Keys.SESSION_SLEEP_LATENCY] = session.sleepLatencyMinutes
            prefs[Keys.SESSION_FIRST_DELAY] = session.firstDelayMinutes
            prefs[Keys.SESSION_CYCLE_INTERVAL] = session.cycleIntervalMinutes
            prefs[Keys.SESSION_SNOOZE_MINUTES] = session.snoozeMinutes
            prefs[Keys.SESSION_FINAL_DEADLINE] = session.finalDeadlineMillis
            prefs[Keys.SESSION_NEXT_ALARM] = session.nextAlarmAtMillis
            prefs[Keys.SESSION_IS_SNOOZED] = session.isSnoozed
            prefs[Keys.SESSION_IS_FINAL_ALARM] = session.isFinalAlarm
            prefs[Keys.SESSION_HAS_ALARM_RUNG] = session.hasAlarmRung
        }
        com.example.widget.WidgetStatusCache.saveLucidAlarmStatus(
            context = context,
            isActive = session.isActive,
            nextAlarmAtMillis = session.nextAlarmAtMillis
        )
        com.example.widget.OniriaQuickWidgetProvider.updateAllWidgets(context)
    }

    suspend fun markAlarmRung() {
        context.lucidNightDataStore.edit { prefs ->
            if (prefs[Keys.SESSION_ACTIVE] == true) {
                prefs[Keys.SESSION_HAS_ALARM_RUNG] = true
            }
        }
    }

    suspend fun clearSession() {
        context.lucidNightDataStore.edit { prefs ->
            prefs[Keys.SESSION_ACTIVE] = false
            prefs[Keys.SESSION_BED_TIME] = 0L
            prefs[Keys.SESSION_WAKEUP_INDEX] = 1
            prefs[Keys.SESSION_FINAL_DEADLINE] = 0L
            prefs[Keys.SESSION_NEXT_ALARM] = 0L
            prefs[Keys.SESSION_IS_SNOOZED] = false
            prefs[Keys.SESSION_IS_FINAL_ALARM] = false
            prefs[Keys.SESSION_HAS_ALARM_RUNG] = false
        }
        com.example.widget.WidgetStatusCache.saveLucidAlarmStatus(
            context = context,
            isActive = false,
            nextAlarmAtMillis = 0L
        )
        com.example.widget.OniriaQuickWidgetProvider.updateAllWidgets(context)
    }
}
