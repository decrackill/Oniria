package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.DreamType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "oniria_settings")

data class AppSettings(
    val defaultDreamType: DreamType = DreamType.NORMAL,
    val showStatsBanner: Boolean = true,
    val apiBaseUrl: String = "",
    val altApiBaseUrl: String = "",
    val apiToken: String = "",
    val autoSyncEnabled: Boolean = false,
    val lastSyncAt: Long? = null,
    val appLockEnabled: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = ""
) {
    val hasAppPin: Boolean get() = pinHash.isNotBlank() && pinSalt.isNotBlank()
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DEFAULT_DREAM_TYPE = stringPreferencesKey("default_dream_type")
        val SHOW_STATS_BANNER = booleanPreferencesKey("show_stats_banner")
        val API_BASE_URL = stringPreferencesKey("api_base_url")
        val ALT_API_BASE_URL = stringPreferencesKey("alt_api_base_url")
        val API_TOKEN = stringPreferencesKey("api_token")
        val AUTO_SYNC_ENABLED = booleanPreferencesKey("auto_sync_enabled")
        val LAST_SYNC_AT = longPreferencesKey("last_sync_at")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val typeName = prefs[Keys.DEFAULT_DREAM_TYPE]
        val dreamType = DreamType.entries.firstOrNull { it.name == typeName } ?: DreamType.NORMAL
        AppSettings(
            defaultDreamType = dreamType,
            showStatsBanner = prefs[Keys.SHOW_STATS_BANNER] ?: true,
            apiBaseUrl = prefs[Keys.API_BASE_URL] ?: "",
            altApiBaseUrl = prefs[Keys.ALT_API_BASE_URL] ?: "",
            apiToken = prefs[Keys.API_TOKEN] ?: "",
            autoSyncEnabled = prefs[Keys.AUTO_SYNC_ENABLED] ?: false,
            lastSyncAt = prefs[Keys.LAST_SYNC_AT],
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            pinHash = prefs[Keys.PIN_HASH] ?: "",
            pinSalt = prefs[Keys.PIN_SALT] ?: ""
        )
    }

    suspend fun setDefaultDreamType(type: DreamType) {
        context.dataStore.edit { it[Keys.DEFAULT_DREAM_TYPE] = type.name }
    }

    suspend fun setShowStatsBanner(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_STATS_BANNER] = show }
    }

    suspend fun setApiBaseUrl(url: String) {
        context.dataStore.edit { it[Keys.API_BASE_URL] = url.trim() }
    }

    suspend fun setAltApiBaseUrl(url: String) {
        context.dataStore.edit { it[Keys.ALT_API_BASE_URL] = url.trim() }
    }

    suspend fun setApiToken(token: String) {
        context.dataStore.edit { it[Keys.API_TOKEN] = token.trim() }
    }

    suspend fun setAutoSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SYNC_ENABLED] = enabled }
    }

    suspend fun setLastSyncAt(timestamp: Long) {
        context.dataStore.edit { it[Keys.LAST_SYNC_AT] = timestamp }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
    }

    suspend fun saveAppPin(pinHash: String, pinSalt: String) {
        context.dataStore.edit {
            it[Keys.PIN_HASH] = pinHash
            it[Keys.PIN_SALT] = pinSalt
        }
    }

    suspend fun clearAppPin() {
        context.dataStore.edit {
            it.remove(Keys.PIN_HASH)
            it.remove(Keys.PIN_SALT)
        }
    }
}
