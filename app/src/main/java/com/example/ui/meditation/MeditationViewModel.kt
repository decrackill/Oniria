package com.example.ui.meditation

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.MeditationConfig
import com.example.data.repository.MeditationRepository
import com.example.domain.model.AmbientSoundscape
import com.example.domain.model.MeditationContent
import com.example.domain.model.MeditationHistoryChartCalculator
import com.example.domain.model.MeditationHistoryCharts
import com.example.domain.model.MeditationMode
import com.example.domain.model.MeditationSessionRecord
import com.example.domain.model.MeditationSoundLibrary
import com.example.domain.model.MeditationSoundSection
import com.example.domain.model.MeditationStats
import com.example.domain.model.MeditationStreakCalculator
import com.example.domain.model.MeditationTab
import com.example.domain.model.SoundLibraryItem
import com.example.domain.model.SyncResult
import com.example.domain.model.ThirdEyeBackdropMix
import com.example.domain.model.ThirdEyeFrequency
import com.example.meditation.MeditationRuntimeState
import com.example.meditation.MeditationService
import com.example.meditation.MeditationVoiceGuide
import com.example.meditation.SpanishVoiceAvailability
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MeditationUiState(
    val config: MeditationConfig = MeditationConfig(),
    val runtime: MeditationRuntimeState = MeditationRuntimeState(),
    val sessions: List<MeditationSessionRecord> = emptyList(),
    val stats: MeditationStats = MeditationStats(),
    val historyCharts: MeditationHistoryCharts = MeditationHistoryCharts(),
    val manualGuidedStepIndex: Int? = null,
    val pendingSyncCount: Int = 0,
    val isSyncing: Boolean = false,
    val syncStatusMessage: String? = null,
    val spanishVoiceAvailability: SpanishVoiceAvailability = SpanishVoiceAvailability.CHECKING,
    val selectedTab: MeditationTab = MeditationTab.PRACTICE,
    val soundSearchQuery: String = "",
    val favoritesOnly: Boolean = false,
    val expandedSections: Set<MeditationSoundSection> = setOf(MeditationSoundSection.AMBIENTS),
    val detailSoundItem: SoundLibraryItem? = null,
    val showSafetyInfoDialog: Boolean = false,
    val pendingBinauralSound: SoundLibraryItem? = null
) {
    val activeMode: MeditationMode
        get() = if (runtime.isRunning) runtime.mode else config.selectedMode

    val activeSoundscape: AmbientSoundscape
        get() = if (runtime.isRunning) runtime.soundscape else config.selectedSoundscape

    val activeDurationMinutes: Int
        get() = if (runtime.isRunning) runtime.durationMinutes else config.selectedDurationMinutes

    val isFreeDurationSelected: Boolean
        get() = if (runtime.isRunning) {
            runtime.isFreeDuration
        } else {
            config.selectedDurationMinutes == MeditationContent.FREE_DURATION_MINUTES
        }

    val activeBreathingVibrationEnabled: Boolean
        get() = if (runtime.isRunning) runtime.breathingVibrationEnabled else config.breathingVibrationEnabled

    val activeVoiceGuideEnabled: Boolean
        get() = if (runtime.isRunning) runtime.voiceGuideEnabled else config.voiceGuideEnabled

    val activeVoiceGuideVolume: Float
        get() = if (runtime.isRunning) runtime.voiceGuideVolume else config.voiceGuideVolume

    val isSpanishVoiceMissing: Boolean
        get() = spanishVoiceAvailability == SpanishVoiceAvailability.MISSING_SPANISH_VOICE ||
            runtime.voiceGuideMissingSpanish

    val activeThirdEyeFrequency: ThirdEyeFrequency
        get() = if (runtime.isRunning) runtime.thirdEyeFrequency else config.thirdEyeFrequency

    val activeThirdEyeBackdropMix: ThirdEyeBackdropMix
        get() = if (runtime.isRunning) runtime.thirdEyeBackdropMix else config.thirdEyeBackdropMix

    val activeThirdEyeVolume: Float
        get() = if (runtime.isRunning) runtime.thirdEyeVolume else config.thirdEyeVolume

    val currentGuidedStepIndex: Int
        get() {
            val steps = MeditationContent.stepsFor(activeMode)
            if (steps.isEmpty()) return 0
            manualGuidedStepIndex?.let { return it.coerceIn(0, steps.lastIndex) }
            return if (runtime.isRunning) {
                MeditationContent.stepIndexAt(
                    mode = activeMode,
                    elapsedMillis = runtime.elapsedMillis,
                    totalDurationMillis = runtime.totalDurationMillis
                )
            } else {
                0
            }
        }
}

class MeditationViewModel(
    private val repository: MeditationRepository,
    private val settingsRepository: SettingsRepository? = null
) : ViewModel() {

    private val manualGuidedStepIndex = MutableStateFlow<Int?>(null)
    private val isSyncing = MutableStateFlow(false)
    private val syncStatusMessage = MutableStateFlow<String?>(null)
    private val spanishVoiceAvailability = MutableStateFlow(SpanishVoiceAvailability.CHECKING)

    private val soundSearchQuery = MutableStateFlow("")
    private val favoritesOnly = MutableStateFlow(false)
    private val expandedSections = MutableStateFlow(setOf(MeditationSoundSection.AMBIENTS))
    private val detailSoundItem = MutableStateFlow<SoundLibraryItem?>(null)
    private val showSafetyInfoDialog = MutableStateFlow(false)
    private val pendingBinauralSound = MutableStateFlow<SoundLibraryItem?>(null)

    private data class ExtraState(
        val pendingSyncCount: Int,
        val isSyncing: Boolean,
        val syncStatusMessage: String?,
        val spanishVoiceAvailability: SpanishVoiceAvailability
    )

    private data class LibraryUiState(
        val searchQuery: String,
        val favoritesOnly: Boolean,
        val expandedSections: Set<MeditationSoundSection>,
        val detailItem: SoundLibraryItem?,
        val showSafetyInfo: Boolean,
        val pendingBinaural: SoundLibraryItem?
    )

    private val syncState = combine(
        repository.pendingSyncCountFlow,
        isSyncing,
        syncStatusMessage,
        spanishVoiceAvailability
    ) { pending, syncing, message, voiceAvail ->
        ExtraState(pending, syncing, message, voiceAvail)
    }

    private val libraryDialogsFlow = combine(
        detailSoundItem,
        showSafetyInfoDialog,
        pendingBinauralSound
    ) { detail, safety, pendingBin ->
        Triple(detail, safety, pendingBin)
    }

    private val libraryUiFlow = combine(
        soundSearchQuery,
        favoritesOnly,
        expandedSections,
        libraryDialogsFlow
    ) { query, favOnly, expanded, dialogs ->
        LibraryUiState(
            searchQuery = query,
            favoritesOnly = favOnly,
            expandedSections = expanded,
            detailItem = dialogs.first,
            showSafetyInfo = dialogs.second,
            pendingBinaural = dialogs.third
        )
    }

    private val sessionsWithStats = repository.sessionsFlow
        .map { sessions ->
            Triple(
                sessions,
                MeditationStreakCalculator.calculate(sessions),
                MeditationHistoryChartCalculator.calculate(sessions)
            )
        }
        .flowOn(Dispatchers.Default)

    private val baseStateFlow = combine(
        repository.configFlow,
        MeditationService.runtimeState,
        sessionsWithStats,
        manualGuidedStepIndex,
        syncState
    ) { config, runtime, sessionsTriple, manualStep, extra ->
        MeditationUiState(
            config = config,
            runtime = runtime,
            sessions = sessionsTriple.first,
            stats = sessionsTriple.second,
            historyCharts = sessionsTriple.third,
            manualGuidedStepIndex = manualStep,
            pendingSyncCount = extra.pendingSyncCount,
            isSyncing = extra.isSyncing,
            syncStatusMessage = extra.syncStatusMessage,
            spanishVoiceAvailability = extra.spanishVoiceAvailability,
            selectedTab = config.lastSelectedTab
        )
    }

    val uiState: StateFlow<MeditationUiState> = combine(
        baseStateFlow,
        libraryUiFlow
    ) { base, lib ->
        base.copy(
            soundSearchQuery = lib.searchQuery,
            favoritesOnly = lib.favoritesOnly,
            expandedSections = lib.expandedSections,
            detailSoundItem = lib.detailItem,
            showSafetyInfoDialog = lib.showSafetyInfo,
            pendingBinauralSound = lib.pendingBinaural
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MeditationUiState()
    )

    fun selectTab(tab: MeditationTab) {
        viewModelScope.launch {
            repository.setLastSelectedTab(tab)
        }
    }

    fun onSoundSearchQueryChange(query: String) {
        soundSearchQuery.value = query
    }

    fun toggleFavoritesOnly() {
        favoritesOnly.value = !favoritesOnly.value
    }

    fun toggleSoundSectionExpanded(section: MeditationSoundSection) {
        expandedSections.update { current ->
            if (section in current) current - section else current + section
        }
    }

    fun toggleFavoriteSound(soundId: String) {
        viewModelScope.launch {
            repository.toggleFavoriteSound(soundId)
        }
    }

    fun openSoundDetail(item: SoundLibraryItem) {
        detailSoundItem.value = item
    }

    fun dismissSoundDetail() {
        detailSoundItem.value = null
    }

    fun openSafetyInfoDialog() {
        showSafetyInfoDialog.value = true
    }

    fun dismissSafetyInfoDialog() {
        showSafetyInfoDialog.value = false
    }

    fun dismissPendingBinauralWarning(context: Context, proceedAndRemember: Boolean) {
        val pending = pendingBinauralSound.value
        pendingBinauralSound.value = null
        if (proceedAndRemember) {
            viewModelScope.launch {
                repository.setBinauralSafetyDismissed(true)
            }
            if (pending?.frequency != null) {
                applyFrequencySelection(context, pending.frequency, startIfIdle = false)
            }
        }
    }

    fun playSoundItem(context: Context, item: SoundLibraryItem, addToMixOnly: Boolean = false) {
        val amb = item.ambient
        val freq = item.frequency

        if (freq != null && freq.requiresHeadphones && !uiState.value.config.binauralSafetyDismissed) {
            pendingBinauralSound.value = item
            return
        }

        viewModelScope.launch {
            if (amb != null) {
                repository.setSoundscape(amb)
                val mix = MeditationSoundLibrary.ambientToBackdropMix(amb)
                repository.setThirdEyeBackdropMix(mix)
                if (uiState.value.runtime.isRunning) {
                    MeditationService.updateThirdEyeAudio(context, uiState.value.activeThirdEyeFrequency, mix)
                } else if (!addToMixOnly) {
                    startWithCurrentConfig(context, overrideMix = mix)
                }
            } else if (freq != null) {
                applyFrequencySelection(context, freq, startIfIdle = !addToMixOnly)
            }
        }
    }

    private fun applyFrequencySelection(
        context: Context,
        frequency: ThirdEyeFrequency,
        startIfIdle: Boolean
    ) {
        val currentMix = uiState.value.activeThirdEyeBackdropMix
        viewModelScope.launch {
            repository.setThirdEyeFrequency(frequency)
            if (uiState.value.runtime.isRunning) {
                MeditationService.updateThirdEyeAudio(context, frequency, currentMix)
            } else if (startIfIdle) {
                startWithCurrentConfig(context, overrideFrequency = frequency)
            }
        }
    }

    fun setAmbientMixVolume(volume: Float) {
        val clamped = volume.coerceIn(0.05f, 1.0f)
        viewModelScope.launch {
            repository.setAmbientMixVolume(clamped)
        }
    }

    fun setFadeInSeconds(context: Context, seconds: Int) {
        val clamped = seconds.coerceIn(1, 10)
        viewModelScope.launch {
            repository.setFadeInSeconds(clamped)
            if (uiState.value.runtime.isRunning) {
                val cfg = uiState.value.config
                MeditationService.updateMixSettings(context, clamped, cfg.fadeOutSeconds, cfg.sleepTimerMinutes)
            }
        }
    }

    fun setFadeOutSeconds(context: Context, seconds: Int) {
        val clamped = seconds.coerceIn(1, 15)
        viewModelScope.launch {
            repository.setFadeOutSeconds(clamped)
            if (uiState.value.runtime.isRunning) {
                val cfg = uiState.value.config
                MeditationService.updateMixSettings(context, cfg.fadeInSeconds, clamped, cfg.sleepTimerMinutes)
            }
        }
    }

    fun setSleepTimerMinutes(context: Context, minutes: Int) {
        val clamped = minutes.coerceIn(0, 120)
        viewModelScope.launch {
            repository.setSleepTimerMinutes(clamped)
            if (uiState.value.runtime.isRunning) {
                val cfg = uiState.value.config
                MeditationService.updateMixSettings(context, cfg.fadeInSeconds, cfg.fadeOutSeconds, clamped)
            }
        }
    }

    fun selectMode(mode: MeditationMode) {
        if (uiState.value.runtime.isRunning) return
        manualGuidedStepIndex.value = 0
        viewModelScope.launch {
            repository.setMode(mode)
        }
    }

    fun selectDuration(minutes: Int) {
        if (uiState.value.runtime.isRunning) return
        viewModelScope.launch {
            repository.setDurationMinutes(minutes)
        }
    }

    fun selectSoundscape(context: Context, soundscape: AmbientSoundscape) {
        viewModelScope.launch {
            repository.setSoundscape(soundscape)
            val mix = MeditationSoundLibrary.ambientToBackdropMix(soundscape)
            repository.setThirdEyeBackdropMix(mix)
            if (uiState.value.runtime.isRunning) {
                MeditationService.updateSoundscape(context, soundscape)
            }
        }
    }

    fun selectThirdEyeFrequency(context: Context, frequency: ThirdEyeFrequency) {
        if (frequency.requiresHeadphones && !uiState.value.config.binauralSafetyDismissed) {
            MeditationSoundLibrary.itemForFrequency(frequency)?.let {
                pendingBinauralSound.value = it
                return
            }
        }
        val currentMix = uiState.value.activeThirdEyeBackdropMix
        viewModelScope.launch {
            repository.setThirdEyeFrequency(frequency)
            if (uiState.value.runtime.isRunning) {
                MeditationService.updateThirdEyeAudio(context, frequency, currentMix)
            }
        }
    }

    fun selectThirdEyeBackdropMix(context: Context, mix: ThirdEyeBackdropMix) {
        val currentFreq = uiState.value.activeThirdEyeFrequency
        viewModelScope.launch {
            repository.setThirdEyeBackdropMix(mix)
            if (uiState.value.runtime.isRunning) {
                MeditationService.updateThirdEyeAudio(context, currentFreq, mix)
            }
        }
    }

    fun setThirdEyeVolume(context: Context, volume: Float) {
        val clamped = volume.coerceIn(0.05f, 0.75f)
        viewModelScope.launch {
            repository.setThirdEyeVolume(clamped)
            if (uiState.value.runtime.isRunning) {
                MeditationService.updateThirdEyeVolume(context, clamped)
            }
        }
    }

    fun setBreathingVibrationEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            repository.setBreathingVibrationEnabled(enabled)
            if (uiState.value.runtime.isRunning) {
                MeditationService.updateBreathingVibration(context, enabled)
            }
        }
    }

    fun checkSpanishVoice(context: Context) {
        MeditationVoiceGuide.probeSpanishVoiceAvailability(context) { availability ->
            spanishVoiceAvailability.value = availability
        }
    }

    fun setVoiceGuideEnabled(context: Context, enabled: Boolean) {
        val currentVol = uiState.value.activeVoiceGuideVolume
        viewModelScope.launch {
            repository.setVoiceGuideEnabled(enabled)
            if (uiState.value.runtime.isRunning) {
                MeditationService.updateVoiceGuide(context, enabled, currentVol)
            }
            if (enabled) {
                checkSpanishVoice(context)
            }
        }
    }

    fun setVoiceGuideVolume(context: Context, volume: Float) {
        val clamped = volume.coerceIn(0.10f, 1.0f)
        val currentEnabled = uiState.value.activeVoiceGuideEnabled
        viewModelScope.launch {
            repository.setVoiceGuideVolume(clamped)
            if (uiState.value.runtime.isRunning) {
                MeditationService.updateVoiceGuide(context, currentEnabled, clamped)
            }
        }
    }

    fun startSession(context: Context) {
        startWithCurrentConfig(context)
    }

    private fun startWithCurrentConfig(
        context: Context,
        overrideFrequency: ThirdEyeFrequency? = null,
        overrideMix: ThirdEyeBackdropMix? = null
    ) {
        manualGuidedStepIndex.value = null
        syncStatusMessage.value = null
        val cfg = uiState.value.config
        if (cfg.voiceGuideEnabled) {
            checkSpanishVoice(context)
        }
        MeditationService.start(
            context = context,
            mode = cfg.selectedMode,
            soundscape = cfg.selectedSoundscape,
            durationMinutes = cfg.selectedDurationMinutes,
            breathingVibrationEnabled = cfg.breathingVibrationEnabled,
            voiceGuideEnabled = cfg.voiceGuideEnabled,
            voiceGuideVolume = cfg.voiceGuideVolume,
            thirdEyeFrequency = overrideFrequency ?: cfg.thirdEyeFrequency,
            thirdEyeBackdropMix = overrideMix ?: cfg.thirdEyeBackdropMix,
            thirdEyeVolume = cfg.thirdEyeVolume,
            fadeInSeconds = cfg.fadeInSeconds,
            fadeOutSeconds = cfg.fadeOutSeconds,
            sleepTimerMinutes = cfg.sleepTimerMinutes
        )
    }

    fun togglePause(context: Context) {
        MeditationService.togglePause(context)
    }

    fun stopSession(context: Context) {
        manualGuidedStepIndex.value = null
        MeditationService.stop(context)
    }

    fun dismissCompletedBanner() {
        MeditationService.clearCompletedBanner()
    }

    fun previousGuidedStep() {
        val steps = MeditationContent.stepsFor(uiState.value.activeMode)
        if (steps.isEmpty()) return
        val current = uiState.value.currentGuidedStepIndex
        manualGuidedStepIndex.value = (current - 1).coerceAtLeast(0)
    }

    fun nextGuidedStep() {
        val steps = MeditationContent.stepsFor(uiState.value.activeMode)
        if (steps.isEmpty()) return
        val current = uiState.value.currentGuidedStepIndex
        manualGuidedStepIndex.value = (current + 1).coerceAtMost(steps.lastIndex)
    }

    fun deleteHistorySession(id: String) {
        viewModelScope.launch {
            repository.deleteSession(id)
            val settingsRepo = settingsRepository ?: return@launch
            val settings = settingsRepo.settingsFlow.first()
            if (settings.autoSyncEnabled &&
                (settings.apiBaseUrl.isNotBlank() || settings.altApiBaseUrl.isNotBlank())
            ) {
                repository.syncWithRemote(
                    primaryUrl = settings.apiBaseUrl,
                    altUrl = settings.altApiBaseUrl,
                    token = settings.apiToken
                )
            }
        }
    }

    fun syncNow() {
        val settingsRepo = settingsRepository ?: return
        if (isSyncing.value) return
        viewModelScope.launch {
            isSyncing.value = true
            val settings = settingsRepo.settingsFlow.first()
            val result = repository.syncWithRemote(
                primaryUrl = settings.apiBaseUrl,
                altUrl = settings.altApiBaseUrl,
                token = settings.apiToken
            )
            syncStatusMessage.value = when (result) {
                is SyncResult.Success -> {
                    settingsRepo.setLastSyncAt(System.currentTimeMillis())
                    "Sesiones sincronizadas: ${result.syncedCount} enviadas, ${result.pulledCount} recibidas."
                }
                is SyncResult.NotConfigured -> result.message
                is SyncResult.Error -> "Sin conexión: ${uiState.value.pendingSyncCount} sesiones pendientes."
            }
            isSyncing.value = false
        }
    }

    companion object {
        fun factory(
            repository: MeditationRepository,
            settingsRepository: SettingsRepository? = null
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MeditationViewModel(repository, settingsRepository) as T
                }
            }
    }
}
