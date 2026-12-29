package com.example.ui.navigation

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.AppContainer
import com.example.alarm.LucidAlarmService
import com.example.domain.model.ExternalDreamListFilter
import com.example.domain.model.SharedDreamFilterBridge
import com.example.domain.model.SymbolCategory
import com.example.meditation.MeditationVoiceGuide
import com.example.ui.detail.DreamDetailScreen
import com.example.ui.detail.DreamDetailViewModel
import com.example.ui.editor.DreamEditorScreen
import com.example.ui.editor.DreamEditorViewModel
import com.example.ui.list.DreamListScreen
import com.example.ui.list.DreamListViewModel
import com.example.ui.lucid.LucidNightScreen
import com.example.ui.lucid.LucidNightViewModel
import com.example.ui.lucid.RealityCheckPromptScreen
import com.example.ui.lucid.SoundMonitorScreen
import com.example.ui.lucid.SoundMonitorViewModel
import com.example.ui.meditation.MeditationScreen
import com.example.ui.meditation.MeditationViewModel
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.statistics.DreamStatisticsScreen
import com.example.ui.statistics.DreamStatisticsViewModel
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.OniriaMotion
import kotlinx.coroutines.launch
import java.net.URLDecoder
import java.net.URLEncoder

object OniriaRoutes {
    const val DREAM_LIST = "dream_list"
    const val DREAM_DETAIL = "dream_detail/{dreamId}"
    const val DREAM_EDITOR = "dream_editor?dreamId={dreamId}&startDictation={startDictation}"
    const val SETTINGS = "settings"
    const val LUCID_NIGHT = "lucid_night"
    const val SOUND_MONITOR = "sound_monitor"
    const val REALITY_CHECK =
        "reality_check?challengeId={challengeId}&challengeText={challengeText}&scheduledAt={scheduledAt}"
    const val MEDITATE = "meditate"
    const val STATISTICS = "statistics"

    fun detail(dreamId: String) = "dream_detail/$dreamId"
    fun createDream(startDictation: Boolean = false) =
        if (startDictation) "dream_editor?startDictation=true" else "dream_editor"
    fun editDream(dreamId: String) = "dream_editor?dreamId=$dreamId"
    fun realityCheck(
        challengeId: String = "",
        challengeText: String = "",
        scheduledAtMillis: Long = 0L
    ): String {
        val encId = URLEncoder.encode(challengeId, Charsets.UTF_8.name())
        val encText = URLEncoder.encode(challengeText, Charsets.UTF_8.name())
        return "reality_check?challengeId=$encId&challengeText=$encText&scheduledAt=$scheduledAtMillis"
    }
}

@Composable
fun OniriaNavHost(
    appContainer: AppContainer,
    pendingDeepLinkRoute: String?,
    onDeepLinkConsumed: () -> Unit,
    onLockAppRequested: () -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current

    LaunchedEffect(pendingDeepLinkRoute) {
        if (!pendingDeepLinkRoute.isNullOrBlank()) {
            navController.navigate(pendingDeepLinkRoute) {
                launchSingleTop = true
            }
            onDeepLinkConsumed()
        }
    }

    NavHost(
        navController = navController,
        startDestination = OniriaRoutes.DREAM_LIST,
        enterTransition = { OniriaMotion.screenEnter(reducedMotion) },
        exitTransition = { OniriaMotion.screenExit(reducedMotion) },
        popEnterTransition = { OniriaMotion.screenPopEnter(reducedMotion) },
        popExitTransition = { OniriaMotion.screenPopExit(reducedMotion) }
    ) {
        composable(route = OniriaRoutes.DREAM_LIST) {
            val vm: DreamListViewModel = viewModel(
                factory = DreamListViewModel.factory(
                    dreamRepository = appContainer.dreamRepository,
                    settingsRepository = appContainer.settingsRepository,
                    lucidNightRepository = appContainer.lucidNightRepository,
                    suggestionPreferencesRepository = appContainer.suggestionPreferencesRepository
                )
            )
            val uiState by vm.uiState.collectAsStateWithLifecycle()
            val pendingFilter by SharedDreamFilterBridge.pendingFilter.collectAsStateWithLifecycle()

            LaunchedEffect(pendingFilter) {
                if (pendingFilter != null) {
                    SharedDreamFilterBridge.consume()?.let { filter ->
                        vm.applyExternalFilter(filter)
                    }
                }
            }

            DreamListScreen(
                uiState = uiState,
                snackbarHostState = snackbarHostState,
                onViewModeChange = vm::setViewMode,
                onPreviousMonth = { vm.changeCalendarMonth(-1) },
                onNextMonth = { vm.changeCalendarMonth(1) },
                onSelectDay = vm::selectCalendarDay,
                onSearchQueryChange = vm::onSearchQueryChange,
                onTypeSelected = vm::onTypeFilterSelected,
                onCustomTypeSelected = vm::onCustomTypeFilterSelected,
                onToggleTagFilter = vm::toggleTagFilter,
                onToggleEmotionFilter = vm::toggleEmotionFilter,
                onToggleCustomEmotionFilter = vm::toggleCustomEmotionFilter,
                onTogglePersonFilter = vm::togglePersonFilter,
                onTogglePlaceFilter = vm::togglePlaceFilter,
                onDateRangeChange = vm::setDateRange,
                onClearFilters = vm::clearFilters,
                onDreamClick = { id ->
                    navController.navigate(OniriaRoutes.detail(id))
                },
                onCreateDreamClick = {
                    navController.navigate(OniriaRoutes.createDream())
                },
                onLucidNightClick = {
                    navController.navigate(OniriaRoutes.LUCID_NIGHT)
                },
                onSoundMonitorClick = {
                    navController.navigate(OniriaRoutes.SOUND_MONITOR)
                },
                onMeditateClick = {
                    navController.navigate(OniriaRoutes.MEDITATE)
                },
                onStatisticsClick = {
                    navController.navigate(OniriaRoutes.STATISTICS)
                },
                onSettingsClick = {
                    navController.navigate(OniriaRoutes.SETTINGS)
                }
            )
        }

        composable(route = OniriaRoutes.MEDITATE) {
            val vm: MeditationViewModel = viewModel(
                factory = MeditationViewModel.factory(
                    repository = appContainer.meditationRepository,
                    settingsRepository = appContainer.settingsRepository
                )
            )
            val uiState by vm.uiState.collectAsStateWithLifecycle()

            MeditationScreen(
                uiState = uiState,
                onBackClick = { navController.popBackStack() },
                onModeSelect = vm::selectMode,
                onDurationSelect = vm::selectDuration,
                onSoundscapeSelect = { soundscape -> vm.selectSoundscape(context, soundscape) },
                onBreathingVibrationToggle = { enabled ->
                    vm.setBreathingVibrationEnabled(context, enabled)
                },
                onVoiceGuideToggle = { enabled ->
                    vm.setVoiceGuideEnabled(context, enabled)
                },
                onVoiceGuideVolumeChange = { vol ->
                    vm.setVoiceGuideVolume(context, vol)
                },
                onCheckSpanishVoice = { vm.checkSpanishVoice(context) },
                onInstallSpanishVoiceClick = {
                    MeditationVoiceGuide.launchInstallSpanishVoice(context)
                },
                onThirdEyeFrequencySelect = { freq -> vm.selectThirdEyeFrequency(context, freq) },
                onThirdEyeMixSelect = { mix -> vm.selectThirdEyeBackdropMix(context, mix) },
                onThirdEyeVolumeChange = { vol -> vm.setThirdEyeVolume(context, vol) },
                onStartClick = { vm.startSession(context) },
                onTogglePauseClick = { vm.togglePause(context) },
                onStopClick = { vm.stopSession(context) },
                onDismissCompleted = vm::dismissCompletedBanner,
                onPreviousGuidedStep = vm::previousGuidedStep,
                onNextGuidedStep = vm::nextGuidedStep,
                onDeleteSession = vm::deleteHistorySession,
                onSyncNowClick = vm::syncNow,
                onTabSelect = vm::selectTab,
                onSoundSearchQueryChange = vm::onSoundSearchQueryChange,
                onToggleFavoritesOnly = vm::toggleFavoritesOnly,
                onToggleSoundSection = vm::toggleSoundSectionExpanded,
                onToggleFavoriteSound = vm::toggleFavoriteSound,
                onOpenSoundDetail = vm::openSoundDetail,
                onDismissSoundDetail = vm::dismissSoundDetail,
                onPlaySoundItem = { item -> vm.playSoundItem(context, item, addToMixOnly = false) },
                onAddSoundItemToMix = { item -> vm.playSoundItem(context, item, addToMixOnly = true) },
                onOpenSafetyInfo = vm::openSafetyInfoDialog,
                onDismissSafetyInfo = vm::dismissSafetyInfoDialog,
                onDismissPendingBinaural = { proceed ->
                    vm.dismissPendingBinauralWarning(context, proceed)
                },
                onAmbientMixVolumeChange = vm::setAmbientMixVolume,
                onFadeInSecondsChange = { sec -> vm.setFadeInSeconds(context, sec) },
                onFadeOutSecondsChange = { sec -> vm.setFadeOutSeconds(context, sec) },
                onSleepTimerSelect = { mins -> vm.setSleepTimerMinutes(context, mins) }
            )
        }

        composable(route = OniriaRoutes.LUCID_NIGHT) {
            val vm: LucidNightViewModel = viewModel(
                factory = LucidNightViewModel.factory(
                    repository = appContainer.lucidNightRepository,
                    scheduler = appContainer.lucidAlarmScheduler,
                    realityCheckRepository = appContainer.realityCheckRepository,
                    realityCheckScheduler = appContainer.realityCheckScheduler,
                    sleepSoundRepository = appContainer.sleepSoundRepository,
                    microphoneCoordinator = appContainer.microphoneCoordinator
                )
            )
            val uiState by vm.uiState.collectAsStateWithLifecycle()

            LucidNightScreen(
                uiState = uiState,
                scheduler = appContainer.lucidAlarmScheduler,
                onBackClick = { navController.popBackStack() },
                onSleepLatencyChange = vm::setSleepLatencyMinutes,
                onFirstDelayChange = vm::setFirstDelayMinutes,
                onMaxWakeupsChange = vm::setMaxWakeups,
                onFinalWakeTimeChange = vm::setFinalWakeTime,
                onRequestStartNight = vm::requestStartConfirmation,
                onDismissConfirmation = vm::dismissConfirmation,
                onConfirmStartNight = { vm.confirmAndStartNight(context) },
                onBackToSleepClick = {
                    vm.backToSleep(context) { LucidAlarmService.stopRinging(context) }
                },
                onFinishNightClick = {
                    vm.finishNight(context) { LucidAlarmService.stopRinging(context) }
                },
                onRecordDreamClick = {
                    LucidAlarmService.stopRinging(context)
                    navController.navigate(OniriaRoutes.createDream())
                },
                onDismissMessage = vm::clearStatusMessage,
                onRealityToggleEnabled = vm::setRealityChecksEnabled,
                onRealityToggleSleepMode = vm::setRealitySleepModeEnabled,
                onRealityDailyCountChange = vm::setRealityDailyCount,
                onRealityStartTimeChange = vm::setRealityStartTime,
                onRealityEndTimeChange = vm::setRealityEndTime,
                onRealityAddChallenge = vm::addRealityChallenge,
                onRealityUpdateChallenge = vm::updateRealityChallenge,
                onRealityDeleteChallenge = vm::deleteRealityChallenge,
                onRealityRestoreDefaults = vm::restoreDefaultRealityChallenges,
                onRealityPracticeNowClick = {
                    navController.navigate(OniriaRoutes.realityCheck())
                },
                onSoundMonitorToggleEnabled = { enabled ->
                    vm.setSoundMonitorEnabled(enabled, context)
                },
                onSoundStartDelayChange = vm::setSoundStartDelayMinutes,
                onSoundSensitivityChange = vm::setSoundSensitivity,
                onSoundClipDurationChange = vm::setSoundClipDurationSeconds,
                onSoundStopMonitorNow = { vm.stopSoundMonitorService(context) },
                onSoundPlayOrStopEvent = vm::togglePlaySoundEvent,
                onSoundToggleStarEvent = { event ->
                    vm.toggleSoundEventStar(event.id, event.starred)
                },
                onSoundDeleteEvent = { event ->
                    vm.deleteSoundEvent(event.id)
                },
                onSoundSelectCategoryFilter = vm::selectSoundCategoryFilter,
                onSoundToggleStarredFilter = vm::toggleStarredSoundFilter,
                onSoundRetentionPolicyChange = vm::setSoundRetentionPolicy,
                onSoundMaxStorageMbChange = vm::setSoundMaxStorageMb,
                onSoundToggleDeleteUnmarkedAfterWake = vm::setSoundDeleteUnmarkedAfterWake,
                onSoundDeleteAllEvents = vm::deleteAllSoundEvents,
                onLoadMoreSoundEvents = vm::loadNextSoundPage,
                onTabSelect = vm::selectTab
            )
        }

        composable(route = OniriaRoutes.SOUND_MONITOR) {
            val vm: SoundMonitorViewModel = viewModel(
                factory = SoundMonitorViewModel.factory(
                    sleepSoundRepository = appContainer.sleepSoundRepository,
                    microphoneCoordinator = appContainer.microphoneCoordinator
                )
            )
            val uiState by vm.uiState.collectAsStateWithLifecycle()

            SoundMonitorScreen(
                uiState = uiState,
                onBackClick = { navController.popBackStack() },
                onStartMonitorClick = { vm.startStandaloneMonitor(context) },
                onStopMonitorClick = { vm.stopStandaloneMonitor(context) },
                onStandaloneDelayChange = vm::setStandaloneStartDelayMinutes,
                onEndTimeEnabledChange = vm::setEndTimeEnabled,
                onEndTimeChange = vm::setEndTime,
                onAutoStartWithLucidNightChange = vm::setAutoStartWithLucidNight,
                onSensitivityChange = vm::setSensitivity,
                onClipDurationChange = vm::setClipDurationSeconds,
                onMinPauseSecondsChange = vm::setMinPauseBetweenClipsSeconds,
                onMaxClipsPerHourChange = vm::setMaxClipsPerHour,
                onRetentionPolicyChange = vm::setRetentionPolicy,
                onMaxStorageMbChange = vm::setMaxStorageMb,
                onToggleDeleteUnmarkedAfterWake = vm::setDeleteUnmarkedAfterWake,
                onRequestNoiseCleanupPreview = vm::requestNoiseCleanupPreview,
                onDismissNoiseCleanupPreview = vm::dismissNoiseCleanupPreview,
                onConfirmNoiseCleanup = vm::confirmDeleteNoiseAndDuplicates,
                onDeleteAllEvents = vm::deleteAllEvents,
                onSelectCategoryFilter = vm::selectCategoryFilter,
                onToggleStarredFilter = vm::toggleStarredFilter,
                onPlayOrStopEvent = vm::togglePlayEvent,
                onToggleStarEvent = { event ->
                    vm.toggleStarEvent(event.id, event.starred)
                },
                onDeleteEvent = { event ->
                    vm.deleteEvent(event.id)
                },
                onLoadMoreEvents = vm::loadNextPage,
                onDismissMessage = vm::clearStatusMessage
            )
        }

        composable(
            route = OniriaRoutes.REALITY_CHECK,
            arguments = listOf(
                navArgument("challengeId") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("challengeText") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("scheduledAt") {
                    type = NavType.LongType
                    defaultValue = 0L
                }
            )
        ) { backStackEntry ->
            val rawId = backStackEntry.arguments?.getString("challengeId").orEmpty()
            val rawText = backStackEntry.arguments?.getString("challengeText").orEmpty()
            val scheduledAt = backStackEntry.arguments?.getLong("scheduledAt") ?: 0L
            val decodedId = runCatching { URLDecoder.decode(rawId, Charsets.UTF_8.name()) }.getOrDefault(rawId)
            val decodedText = runCatching { URLDecoder.decode(rawText, Charsets.UTF_8.name()) }.getOrDefault(rawText)

            RealityCheckPromptScreen(
                initialChallengeId = decodedId,
                initialChallengeText = decodedText,
                initialScheduledAtMillis = scheduledAt,
                repository = appContainer.realityCheckRepository,
                onDoneBack = { navController.popBackStack() }
            )
        }

        composable(
            route = OniriaRoutes.DREAM_DETAIL,
            arguments = listOf(
                navArgument("dreamId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val dreamId = backStackEntry.arguments?.getString("dreamId").orEmpty()
            val vm: DreamDetailViewModel = viewModel(
                key = "detail_$dreamId",
                factory = DreamDetailViewModel.factory(
                    dreamId = dreamId,
                    dreamRepository = appContainer.dreamRepository
                )
            )
            val uiState by vm.uiState.collectAsStateWithLifecycle()

            DreamDetailScreen(
                uiState = uiState,
                onBackClick = { navController.popBackStack() },
                onEditClick = { id ->
                    navController.navigate(OniriaRoutes.editDream(id))
                },
                onDeleteConfirm = {
                    vm.softDelete {
                        navController.popBackStack()
                        scope.launch {
                            val result = snackbarHostState.showSnackbar(
                                message = "Sueño movido a la papelera",
                                actionLabel = "Deshacer",
                                duration = SnackbarDuration.Short
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                appContainer.dreamRepository.restoreDream(dreamId)
                            }
                        }
                    }
                }
            )
        }

        composable(
            route = OniriaRoutes.DREAM_EDITOR,
            arguments = listOf(
                navArgument("dreamId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("startDictation") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val dreamId = backStackEntry.arguments?.getString("dreamId")
            val startDictation = backStackEntry.arguments?.getBoolean("startDictation") ?: false
            val vm: DreamEditorViewModel = viewModel(
                key = "editor_${dreamId ?: "new"}",
                factory = DreamEditorViewModel.factory(
                    dreamId = dreamId,
                    dreamRepository = appContainer.dreamRepository,
                    settingsRepository = appContainer.settingsRepository,
                    realityCheckRepository = appContainer.realityCheckRepository,
                    suggestionPreferencesRepository = appContainer.suggestionPreferencesRepository
                )
            )
            val uiState by vm.uiState.collectAsStateWithLifecycle()

            DreamEditorScreen(
                uiState = uiState,
                autoStartDictation = startDictation,
                onBackClick = { navController.popBackStack() },
                onTituloChange = vm::onTituloChange,
                onRelatoChange = vm::onRelatoChange,
                onRelatoDictationFinished = vm::onRelatoDictationFinished,
                onFechaHoraChange = vm::onFechaHoraChange,
                onTipoChange = vm::onTipoChange,
                onCustomTypeSelected = vm::onCustomTypeSelected,
                onCreateCustomDreamType = vm::createAndSelectCustomDreamType,
                onToggleEmotion = vm::toggleEmotion,
                onToggleCustomEmotion = vm::toggleCustomEmotion,
                onAddCustomEmotion = vm::addAndSelectCustomEmotion,
                onAcceptNarrativeSuggestion = vm::acceptNarrativeSuggestion,
                onDismissNarrativeSuggestion = vm::dismissNarrativeSuggestion,
                onIntensidadChange = vm::onIntensidadChange,
                onClaridadChange = vm::onClaridadChange,
                onCalidadChange = vm::onCalidadChange,
                onAddEtiqueta = vm::addEtiqueta,
                onRemoveEtiqueta = vm::removeEtiqueta,
                onAddPersona = vm::addPersona,
                onRemovePersona = vm::removePersona,
                onAddLugar = vm::addLugar,
                onRemoveLugar = vm::removeLugar,
                onNotasChange = vm::onNotasChange,
                onDiscardDraft = vm::discardDraft,
                onTranscribeAudio = vm::transcribeAudio,
                onApplyRealitySuggestion = vm::applyPracticedRealitySuggestion,
                onSaveClick = {
                    vm.saveDream {
                        navController.popBackStack()
                    }
                }
            )
        }

        composable(route = OniriaRoutes.STATISTICS) {
            val vm: DreamStatisticsViewModel = viewModel(
                factory = DreamStatisticsViewModel.factory(
                    dreamRepository = appContainer.dreamRepository,
                    realityCheckRepository = appContainer.realityCheckRepository,
                    meditationRepository = appContainer.meditationRepository,
                    lucidNightRepository = appContainer.lucidNightRepository,
                    sleepSoundRepository = appContainer.sleepSoundRepository
                )
            )
            val uiState by vm.uiState.collectAsStateWithLifecycle()

            fun navigateToFilteredDreams(filter: ExternalDreamListFilter) {
                SharedDreamFilterBridge.publish(
                    filter.copy(
                        dateFromMillis = uiState.dateFromMillis,
                        dateToMillis = uiState.dateToMillis
                    )
                )
                navController.navigate(OniriaRoutes.DREAM_LIST) {
                    launchSingleTop = true
                }
            }

            DreamStatisticsScreen(
                uiState = uiState,
                onBackClick = { navController.popBackStack() },
                onPresetSelect = vm::selectPreset,
                onDateRangeChange = vm::setDateRange,
                onClearDateFilter = vm::clearDateFilter,
                onSymbolFilterSelect = vm::selectSymbolFilter,
                onSectionSelect = vm::selectSection,
                onEmotionRangeSelect = vm::selectEmotionRange,
                onDreamTypeClick = { type ->
                    navigateToFilteredDreams(ExternalDreamListFilter(type = type))
                },
                onCustomDreamTypeClick = { customName ->
                    navigateToFilteredDreams(ExternalDreamListFilter(customType = customName))
                },
                onEmotionClick = { item ->
                    navigateToFilteredDreams(
                        ExternalDreamListFilter(
                            emotion = item.emotion,
                            customEmotion = item.customName
                        )
                    )
                },
                onSymbolClick = { symbol ->
                    navigateToFilteredDreams(
                        when (symbol.category) {
                            SymbolCategory.TAG -> ExternalDreamListFilter(tag = symbol.name)
                            SymbolCategory.PERSON -> ExternalDreamListFilter(person = symbol.name)
                            SymbolCategory.PLACE -> ExternalDreamListFilter(place = symbol.name)
                        }
                    )
                },
                onToggleSeriesKey = vm::toggleSeriesKey,
                onQualityClarityMetricSelect = vm::selectQualityClarityMetric,
                onRadarModeSelect = vm::selectRadarMode
            )
        }

        composable(route = OniriaRoutes.SETTINGS) {
            val vm: SettingsViewModel = viewModel(
                factory = SettingsViewModel.factory(
                    dreamRepository = appContainer.dreamRepository,
                    settingsRepository = appContainer.settingsRepository,
                    meditationRepository = appContainer.meditationRepository,
                    fullBackupManager = appContainer.fullBackupManager,
                    realityCheckRepository = appContainer.realityCheckRepository,
                    realityCheckScheduler = appContainer.realityCheckScheduler,
                    suggestionPreferencesRepository = appContainer.suggestionPreferencesRepository
                )
            )
            val uiState by vm.uiState.collectAsStateWithLifecycle()

            SettingsScreen(
                uiState = uiState,
                onBackClick = { navController.popBackStack() },
                onDefaultTypeSelected = vm::setDefaultDreamType,
                onShowStatsBannerChange = vm::setShowStatsBanner,
                onApiBaseUrlChange = vm::setApiBaseUrl,
                onAltApiBaseUrlChange = vm::setAltApiBaseUrl,
                onApiTokenChange = vm::setApiToken,
                onAutoSyncChange = vm::setAutoSyncEnabled,
                onTestConnectionClick = vm::testConnection,
                onSyncNowClick = vm::syncNow,
                onAppLockToggle = vm::setAppLockEnabled,
                onSaveAppPin = { pin -> vm.saveAppPin(pin, enableLockAfterSave = true) },
                onClearAppPin = vm::clearAppPin,
                onLockNowClick = onLockAppRequested,
                onRestoreDream = vm::restoreDream,
                onPermanentDeleteDream = vm::permanentlyDeleteDream,
                onEmptyTrash = vm::emptyTrash,
                onExportJson = vm::buildExportJson,
                onImportJson = vm::importJson,
                onExportAllZip = vm::exportAllToZip,
                onBuildShareableZip = vm::buildShareableZipFile,
                onExportAllZipWithOptions = vm::exportAllToZipWithOptions,
                onBuildShareableZipWithOptions = vm::buildShareableZipFileWithOptions,
                onImportAllZip = vm::importAllFromZip,
                onAddAlias = vm::addAlias,
                onUpdateAlias = vm::updateAlias,
                onDeleteAlias = vm::deleteAlias,
                onRenameCustomEmotion = vm::renameCustomEmotion,
                onDeleteCustomEmotion = vm::deleteCustomEmotion,
                onCreateCustomDreamType = vm::createCustomDreamType,
                onUpdateCustomDreamType = vm::updateCustomDreamType,
                onDeleteCustomDreamType = vm::deleteCustomDreamType
            )
        }
    }
}
