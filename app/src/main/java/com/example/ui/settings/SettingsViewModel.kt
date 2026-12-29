package com.example.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.alarm.RealityCheckScheduler
import com.example.data.local.DreamJsonSerializer
import com.example.data.local.FullBackupImportResult
import com.example.data.local.OniriaFullBackupManager
import com.example.data.preferences.AppSettings
import com.example.data.preferences.RealityCheckRepository
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.SuggestionPreferencesRepository
import com.example.data.remote.ConnectionTestResult
import com.example.data.repository.DreamRepository
import com.example.data.repository.MeditationRepository
import com.example.domain.model.CustomDreamType
import com.example.domain.model.Dream
import com.example.domain.model.DreamAlias
import com.example.domain.model.DreamType
import com.example.domain.model.ImportResult
import com.example.domain.model.SuggestionTargetCategory
import com.example.domain.model.SyncResult
import com.example.ui.security.AppLockManager
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ConnectionTestStatus(
    val message: String,
    val isSuccess: Boolean
)

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val activeDreamCount: Int = 0,
    val pendingSyncCount: Int = 0,
    val deletedDreams: List<Dream> = emptyList(),
    val aliases: List<DreamAlias> = SuggestionPreferencesRepository.defaultAliases(),
    val customEmotions: List<String> = emptyList(),
    val customDreamTypes: List<CustomDreamType> = emptyList(),
    val isSyncing: Boolean = false,
    val syncStatusMessage: String? = null,
    val isTestingConnection: Boolean = false,
    val connectionTestStatus: ConnectionTestStatus? = null
)

class SettingsViewModel(
    private val dreamRepository: DreamRepository,
    private val settingsRepository: SettingsRepository,
    private val meditationRepository: MeditationRepository? = null,
    private val fullBackupManager: OniriaFullBackupManager? = null,
    private val realityCheckRepository: RealityCheckRepository? = null,
    private val realityCheckScheduler: RealityCheckScheduler? = null,
    private val suggestionPreferencesRepository: SuggestionPreferencesRepository? = null
) : ViewModel() {

    private val isSyncing = MutableStateFlow(false)
    private val syncStatusMessage = MutableStateFlow<String?>(null)
    private val isTestingConnection = MutableStateFlow(false)
    private val connectionTestStatus = MutableStateFlow<ConnectionTestStatus?>(null)

    private data class RemoteActionState(
        val isSyncing: Boolean,
        val syncStatusMessage: String?,
        val isTestingConnection: Boolean,
        val connectionTestStatus: ConnectionTestStatus?
    )

    private val remoteActionState = combine(
        isSyncing,
        syncStatusMessage,
        isTestingConnection,
        connectionTestStatus
    ) { syncing, syncMsg, testing, testStatus ->
        RemoteActionState(syncing, syncMsg, testing, testStatus)
    }

    private val totalPendingSyncFlow = combine(
        dreamRepository.observePendingSyncCount(),
        meditationRepository?.pendingSyncCountFlow ?: flowOf(0)
    ) { dreamPending, meditationPending ->
        dreamPending + meditationPending
    }

    private val suggestionPrefsCombined = combine(
        suggestionPreferencesRepository?.aliasesFlow
            ?: flowOf(SuggestionPreferencesRepository.defaultAliases()),
        suggestionPreferencesRepository?.customEmotionsFlow
            ?: flowOf(emptyList()),
        dreamRepository.observeCustomDreamTypes()
    ) { aliases, customEmotions, customDreamTypes ->
        Triple(aliases, customEmotions, customDreamTypes)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        combine(
            settingsRepository.settingsFlow,
            dreamRepository.observeDreams(includeDeleted = false),
            totalPendingSyncFlow,
            dreamRepository.observeDeletedDreams()
        ) { settings, activeDreams, pendingCount, deletedDreams ->
            BaseSettingsData(settings, activeDreams.size, pendingCount, deletedDreams)
        },
        remoteActionState,
        suggestionPrefsCombined
    ) { base, remote, suggestionPrefs ->
        SettingsUiState(
            settings = base.settings,
            activeDreamCount = base.activeDreamCount,
            pendingSyncCount = base.pendingSyncCount,
            deletedDreams = base.deletedDreams,
            aliases = suggestionPrefs.first,
            customEmotions = suggestionPrefs.second,
            customDreamTypes = suggestionPrefs.third,
            isSyncing = remote.isSyncing,
            syncStatusMessage = remote.syncStatusMessage,
            isTestingConnection = remote.isTestingConnection,
            connectionTestStatus = remote.connectionTestStatus
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    private data class BaseSettingsData(
        val settings: AppSettings,
        val activeDreamCount: Int,
        val pendingSyncCount: Int,
        val deletedDreams: List<Dream>
    )

    fun setDefaultDreamType(type: DreamType) {
        viewModelScope.launch {
            settingsRepository.setDefaultDreamType(type)
        }
    }

    fun setShowStatsBanner(show: Boolean) {
        viewModelScope.launch {
            settingsRepository.setShowStatsBanner(show)
        }
    }

    fun addAlias(triggersRaw: String, target: String, category: SuggestionTargetCategory) {
        val repo = suggestionPreferencesRepository ?: return
        viewModelScope.launch {
            repo.addAlias(triggersRaw, target, category)
        }
    }

    fun updateAlias(id: String, triggersRaw: String, target: String, category: SuggestionTargetCategory) {
        val repo = suggestionPreferencesRepository ?: return
        viewModelScope.launch {
            repo.updateAlias(id, triggersRaw, target, category)
        }
    }

    fun deleteAlias(id: String) {
        val repo = suggestionPreferencesRepository ?: return
        viewModelScope.launch {
            repo.deleteAlias(id)
        }
    }

    fun renameCustomEmotion(oldName: String, newName: String) {
        val repo = suggestionPreferencesRepository ?: return
        viewModelScope.launch {
            repo.renameCustomEmotion(oldName, newName)
            dreamRepository.renameCustomEmotionInDreams(oldName, newName)
        }
    }

    fun deleteCustomEmotion(name: String) {
        val repo = suggestionPreferencesRepository ?: return
        viewModelScope.launch {
            repo.deleteCustomEmotion(name)
        }
    }

    fun createCustomDreamType(name: String, colorHex: String) {
        viewModelScope.launch {
            dreamRepository.saveCustomDreamType(
                CustomDreamType(name = name.trim(), colorHex = colorHex.trim())
            )
        }
    }

    fun updateCustomDreamType(id: String, newName: String, newColorHex: String) {
        viewModelScope.launch {
            dreamRepository.updateCustomDreamType(id, newName, newColorHex)
        }
    }

    fun deleteCustomDreamType(id: String) {
        viewModelScope.launch {
            dreamRepository.deleteCustomDreamType(id)
        }
    }

    fun setApiBaseUrl(url: String) {
        connectionTestStatus.value = null
        viewModelScope.launch {
            settingsRepository.setApiBaseUrl(url)
        }
    }

    fun setAltApiBaseUrl(url: String) {
        connectionTestStatus.value = null
        viewModelScope.launch {
            settingsRepository.setAltApiBaseUrl(url)
        }
    }

    fun setApiToken(token: String) {
        connectionTestStatus.value = null
        viewModelScope.launch {
            settingsRepository.setApiToken(token)
        }
    }

    fun setAutoSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAutoSyncEnabled(enabled)
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAppLockEnabled(enabled)
        }
    }

    fun saveAppPin(pin: String, enableLockAfterSave: Boolean = true) {
        viewModelScope.launch {
            val salt = AppLockManager.generateSalt()
            val hash = AppLockManager.hashPin(pin, salt)
            settingsRepository.saveAppPin(hash, salt)
            if (enableLockAfterSave) {
                settingsRepository.setAppLockEnabled(true)
            }
        }
    }

    fun clearAppPin(disableLockIfNoBiometric: Boolean) {
        viewModelScope.launch {
            settingsRepository.clearAppPin()
            if (disableLockIfNoBiometric) {
                settingsRepository.setAppLockEnabled(false)
            }
        }
    }

    fun testConnection() {
        if (isTestingConnection.value) return
        viewModelScope.launch {
            isTestingConnection.value = true
            val currentSettings = settingsRepository.settingsFlow.first()
            val status = when (
                dreamRepository.testConnection(
                    primaryUrl = currentSettings.apiBaseUrl,
                    altUrl = currentSettings.altApiBaseUrl,
                    token = currentSettings.apiToken
                )
            ) {
                is ConnectionTestResult.Connected -> ConnectionTestStatus(
                    message = "Conectado",
                    isSuccess = true
                )
                ConnectionTestResult.InvalidToken -> ConnectionTestStatus(
                    message = "Token incorrecto",
                    isSuccess = false
                )
                ConnectionTestResult.ServerNotFound -> ConnectionTestStatus(
                    message = "No se encuentra el servidor",
                    isSuccess = false
                )
            }
            connectionTestStatus.value = status
            isTestingConnection.value = false
        }
    }

    fun syncNow() {
        if (isSyncing.value) return
        viewModelScope.launch {
            isSyncing.value = true
            val currentSettings = settingsRepository.settingsFlow.first()
            val dreamResult = dreamRepository.syncWithRemote(
                primaryUrl = currentSettings.apiBaseUrl,
                altUrl = currentSettings.altApiBaseUrl,
                token = currentSettings.apiToken
            )
            val meditationResult = meditationRepository?.syncWithRemote(
                primaryUrl = currentSettings.apiBaseUrl,
                altUrl = currentSettings.altApiBaseUrl,
                token = currentSettings.apiToken
            )
            syncStatusMessage.value = when {
                dreamResult is SyncResult.NotConfigured -> dreamResult.message
                dreamResult is SyncResult.Success && meditationResult is SyncResult.Success -> {
                    settingsRepository.setLastSyncAt(System.currentTimeMillis())
                    "Sincronización completada: sueños (${dreamResult.syncedCount} env, ${dreamResult.pulledCount} rec) y meditación (${meditationResult.syncedCount} env, ${meditationResult.pulledCount} rec)."
                }
                dreamResult is SyncResult.Success && meditationResult == null -> {
                    settingsRepository.setLastSyncAt(System.currentTimeMillis())
                    "Sincronización completada: ${dreamResult.syncedCount} enviados, ${dreamResult.pulledCount} recibidos."
                }
                dreamResult is SyncResult.Success && meditationResult is SyncResult.Error -> {
                    "Sueños sincronizados (${dreamResult.syncedCount}), pero sesiones quedaron pendientes (${meditationResult.message})."
                }
                dreamResult is SyncResult.Error && meditationResult is SyncResult.Success -> {
                    "Sesiones sincronizadas (${meditationResult.syncedCount}), error en sueños: ${dreamResult.message}"
                }
                dreamResult is SyncResult.Error -> dreamResult.message
                else -> "Sincronización finalizada."
            }
            isSyncing.value = false
        }
    }

    fun restoreDream(id: String) {
        viewModelScope.launch {
            dreamRepository.restoreDream(id)
        }
    }

    fun permanentlyDeleteDream(id: String) {
        viewModelScope.launch {
            dreamRepository.permanentlyDeleteDream(id)
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            dreamRepository.emptyTrash()
        }
    }

    suspend fun buildExportJson(): String {
        val all = dreamRepository.observeDreams(includeDeleted = true).first()
        return withContext(Dispatchers.Default) {
            DreamJsonSerializer.exportToJson(all)
        }
    }

    suspend fun importJson(jsonString: String): Result<ImportResult> = withContext(Dispatchers.IO) {
        dreamRepository.importFromJson(jsonString)
    }

    suspend fun exportAllToZip(outputStream: OutputStream): Result<Unit> =
        exportAllToZipWithOptions(outputStream, includeSleepSoundClips = false)

    suspend fun exportAllToZipWithOptions(
        outputStream: OutputStream,
        includeSleepSoundClips: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val manager = fullBackupManager
            ?: return@withContext Result.failure(IllegalStateException("Respaldo ZIP no disponible."))
        runCatching {
            manager.exportAllToZip(
                outputStream = outputStream,
                includeSleepSoundClips = includeSleepSoundClips
            )
        }
    }

    suspend fun buildShareableZipFile(): Result<File> =
        buildShareableZipFileWithOptions(includeSleepSoundClips = false)

    suspend fun buildShareableZipFileWithOptions(
        includeSleepSoundClips: Boolean
    ): Result<File> = withContext(Dispatchers.IO) {
        val manager = fullBackupManager
            ?: return@withContext Result.failure(IllegalStateException("Respaldo ZIP no disponible."))
        runCatching {
            manager.createShareableZipFile(includeSleepSoundClips = includeSleepSoundClips)
        }
    }

    suspend fun importAllFromZip(inputStream: InputStream): Result<FullBackupImportResult> =
        withContext(Dispatchers.IO) {
            val manager = fullBackupManager
                ?: return@withContext Result.failure(IllegalStateException("Importación ZIP no disponible."))
            val res = manager.importAllFromZip(inputStream)
            if (res.isSuccess && realityCheckRepository != null && realityCheckScheduler != null) {
                realityCheckScheduler.syncTodayScheduleAndAlarms(
                    repository = realityCheckRepository,
                    forceRegenerate = true
                )
            }
            res
        }

    companion object {
        fun factory(
            dreamRepository: DreamRepository,
            settingsRepository: SettingsRepository,
            meditationRepository: MeditationRepository? = null,
            fullBackupManager: OniriaFullBackupManager? = null,
            realityCheckRepository: RealityCheckRepository? = null,
            realityCheckScheduler: RealityCheckScheduler? = null,
            suggestionPreferencesRepository: SuggestionPreferencesRepository? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SettingsViewModel(
                    dreamRepository = dreamRepository,
                    settingsRepository = settingsRepository,
                    meditationRepository = meditationRepository,
                    fullBackupManager = fullBackupManager,
                    realityCheckRepository = realityCheckRepository,
                    realityCheckScheduler = realityCheckScheduler,
                    suggestionPreferencesRepository = suggestionPreferencesRepository
                ) as T
            }
        }
    }
}
