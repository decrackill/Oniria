package com.example.ui.lucid

import android.content.Context
import android.media.MediaPlayer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.alarm.AlarmScheduleResult
import com.example.alarm.LucidAlarmScheduler
import com.example.alarm.LucidAlarmService
import com.example.alarm.RealityCheckScheduler
import com.example.data.preferences.LucidNightRepository
import com.example.data.preferences.RealityCheckRepository
import com.example.data.preferences.SleepSoundRepository
import com.example.domain.model.LucidMorningRecord
import com.example.domain.model.LucidNightConfig
import com.example.domain.model.LucidNightPlan
import com.example.domain.model.LucidNightPlanner
import com.example.domain.model.LucidNightSession
import com.example.domain.model.RealityCheckChallenge
import com.example.domain.model.RealityCheckConfig
import com.example.domain.model.RealityCheckDefaults
import com.example.domain.model.RealityCheckPlanner
import com.example.domain.model.RealityCheckStats
import com.example.domain.model.SleepMonitorRuntimeState
import com.example.domain.model.SleepMonitorSensitivity
import com.example.domain.model.SleepSoundCategory
import com.example.domain.model.SleepSoundEvent
import com.example.domain.model.SleepSoundMonitorConfig
import com.example.domain.model.SleepSoundRetentionPolicy
import com.example.domain.model.SleepSoundTimelineSummary
import com.example.sleep.MicrophoneCoordinator
import com.example.sleep.SleepSoundMonitorService
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicLong

data class LucidNightUiState(
    val config: LucidNightConfig = LucidNightConfig(),
    val session: LucidNightSession = LucidNightSession(),
    val previewPlan: LucidNightPlan = LucidNightPlanner.buildPreviewPlan(
        System.currentTimeMillis(),
        LucidNightConfig()
    ),
    val nowMillis: Long = System.currentTimeMillis(),
    val isRinging: Boolean = false,
    val showConfirmDialog: Boolean = false,
    val confirmPlan: LucidNightPlan? = null,
    val statusMessage: String? = null,
    val missingExactAlarmPermission: Boolean = false,
    val realityConfig: RealityCheckConfig = RealityCheckConfig(),
    val realityChallenges: List<RealityCheckChallenge> = RealityCheckDefaults.DEFAULT_CHALLENGES,
    val todayRealitySchedule: List<Long> = emptyList(),
    val realityStats: RealityCheckStats = RealityCheckStats(),
    val soundMonitorConfig: SleepSoundMonitorConfig = SleepSoundMonitorConfig(),
    val soundEvents: List<SleepSoundEvent> = emptyList(),
    val filteredSoundEvents: List<SleepSoundEvent> = emptyList(),
    val soundTimelineSummary: SleepSoundTimelineSummary = SleepSoundTimelineSummary(),
    val totalSoundEventsCount: Int = 0,
    val filteredSoundEventsCount: Int = 0,
    val hasMoreSoundEvents: Boolean = false,
    val isSoundDataLoading: Boolean = false,
    val isLoadingSoundPage: Boolean = false,
    val selectedSoundCategoryFilter: SleepSoundCategory? = null,
    val starredSoundOnlyFilter: Boolean = false,
    val soundRuntimeState: SleepMonitorRuntimeState = SleepMonitorRuntimeState(),
    val playingSoundEventId: String? = null,
    val usedSoundStorageBytes: Long = 0L,
    val pendingWakeupReviewEvents: List<SleepSoundEvent> = emptyList(),
    val selectedTab: LucidNightTab = LucidNightTab.NIGHT,
    val morningRecords: List<LucidMorningRecord> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class LucidNightViewModel(
    private val repository: LucidNightRepository,
    private val scheduler: LucidAlarmScheduler,
    private val realityCheckRepository: RealityCheckRepository? = null,
    private val realityCheckScheduler: RealityCheckScheduler? = null,
    private val sleepSoundRepository: SleepSoundRepository? = null,
    private val microphoneCoordinator: MicrophoneCoordinator? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val showConfirmDialog = MutableStateFlow(false)
    private val confirmPlan = MutableStateFlow<LucidNightPlan?>(null)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val missingExactAlarmPermission = MutableStateFlow(false)

    private val selectedSoundCategoryFilter = MutableStateFlow<SleepSoundCategory?>(null)
    private val starredSoundOnlyFilter = MutableStateFlow(false)
    private val playingSoundEventId = MutableStateFlow<String?>(null)

    private val pagedSoundEvents = MutableStateFlow<List<SleepSoundEvent>>(emptyList())
    private val isSoundDataLoading = MutableStateFlow(sleepSoundRepository != null)
    private val isLoadingSoundPage = MutableStateFlow(false)
    private val hasMoreSoundEvents = MutableStateFlow(false)
    private val pendingWakeupReviewEvents = MutableStateFlow<List<SleepSoundEvent>>(emptyList())

    private var currentSoundOffset: Int = 0
    private var lastObservedTotalCount: Int = -1
    private var pageLoadJob: Job? = null
    private val pageGeneration = AtomicLong(0L)

    private var mediaPlayer: MediaPlayer? = null
    private var preparePlaybackJob: Job? = null
    private val playbackToken = AtomicLong(0L)

    private val clockTicker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(15_000L)
        }
    }

    init {
        if (realityCheckRepository != null && realityCheckScheduler != null) {
            viewModelScope.launch(ioDispatcher) {
                val cfg = realityCheckRepository.getConfig()
                if (cfg.enabled) {
                    realityCheckScheduler.syncTodayScheduleAndAlarms(
                        repository = realityCheckRepository,
                        forceRegenerate = false
                    )
                }
            }
        }
        if (sleepSoundRepository != null) {
            // 1. Load first page (20 items) & wakeup preview immediately on IO without scanning disk
            observeSoundFiltersAndLoadPages(sleepSoundRepository)
            // 2. Run lazy file-size backfill + fast-path cleanup off-main without blocking UI paint
            viewModelScope.launch(ioDispatcher) {
                runCatching {
                    val backfilled = sleepSoundRepository.backfillMissingFileSizesIfNeeded(batchSize = 250)
                    val cleanupPlan = sleepSoundRepository.runAutoCleanup()
                    if (cleanupPlan.eventsToDelete.isNotEmpty()) {
                        refreshFirstSoundPage()
                        refreshPendingWakeupPreview()
                    } else if (backfilled > 0) {
                        // SQL totalStorageBytesFlow updates automatically via Room invalidation
                    }
                }
            }
        }
    }

    private fun observeSoundFiltersAndLoadPages(repo: SleepSoundRepository) {
        viewModelScope.launch(ioDispatcher) {
            combine(
                selectedSoundCategoryFilter,
                starredSoundOnlyFilter,
                repo.summaryFlow.map { it.totalCount }.distinctUntilChanged()
            ) { category, starredOnly, totalCount ->
                Triple(category, starredOnly, totalCount)
            }
                .distinctUntilChanged()
                .collect { (category, starredOnly, totalCount) ->
                    lastObservedTotalCount = totalCount
                    loadSoundPageInternal(
                        repo = repo,
                        category = category,
                        starredOnly = starredOnly,
                        reset = true
                    )
                    pendingWakeupReviewEvents.value = repo.getPendingWakeupReviewEvents(limit = WAKEUP_PREVIEW_LIMIT)
                }
        }
    }

    private fun refreshFirstSoundPage() {
        val repo = sleepSoundRepository ?: return
        loadSoundPageInternal(
            repo = repo,
            category = selectedSoundCategoryFilter.value,
            starredOnly = starredSoundOnlyFilter.value,
            reset = true
        )
    }

    private fun refreshPendingWakeupPreview() {
        val repo = sleepSoundRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            pendingWakeupReviewEvents.value = repo.getPendingWakeupReviewEvents(limit = WAKEUP_PREVIEW_LIMIT)
        }
    }

    fun loadNextSoundPage() {
        val repo = sleepSoundRepository ?: return
        if (isLoadingSoundPage.value || !hasMoreSoundEvents.value) return
        loadSoundPageInternal(
            repo = repo,
            category = selectedSoundCategoryFilter.value,
            starredOnly = starredSoundOnlyFilter.value,
            reset = false
        )
    }

    private fun loadSoundPageInternal(
        repo: SleepSoundRepository,
        category: SleepSoundCategory?,
        starredOnly: Boolean,
        reset: Boolean
    ) {
        val generation = pageGeneration.incrementAndGet()
        pageLoadJob?.cancel()
        pageLoadJob = viewModelScope.launch(ioDispatcher) {
            val offset = if (reset) 0 else currentSoundOffset
            if (reset) {
                isSoundDataLoading.value = pagedSoundEvents.value.isEmpty()
            } else {
                isLoadingSoundPage.value = true
            }
            try {
                // Fetch PAGE_SIZE + 1 or compare against SQL count to know cleanly if more rows exist
                val fetched = repo.getTimelinePage(
                    selectedCategory = category,
                    starredOnly = starredOnly,
                    limit = SOUND_PAGE_SIZE + 1,
                    offset = offset
                )
                if (generation != pageGeneration.get()) return@launch
                val hasMore = fetched.size > SOUND_PAGE_SIZE
                val pageItems = if (hasMore) fetched.subList(0, SOUND_PAGE_SIZE) else fetched
                if (reset) {
                    pagedSoundEvents.value = pageItems
                    currentSoundOffset = pageItems.size
                } else {
                    val existingIds = pagedSoundEvents.value.asSequence().map { it.id }.toHashSet()
                    val dedupedNew = pageItems.filter { it.id !in existingIds }
                    pagedSoundEvents.value = pagedSoundEvents.value + dedupedNew
                    currentSoundOffset = offset + pageItems.size
                }
                hasMoreSoundEvents.value = hasMore
            } finally {
                if (generation == pageGeneration.get()) {
                    isSoundDataLoading.value = false
                    isLoadingSoundPage.value = false
                }
            }
        }
    }

    private data class DialogState(
        val showConfirm: Boolean,
        val confirmPlan: LucidNightPlan?,
        val message: String?,
        val missingExact: Boolean
    )

    private data class RealityState(
        val config: RealityCheckConfig,
        val challenges: List<RealityCheckChallenge>,
        val todaySchedule: List<Long>,
        val stats: RealityCheckStats,
        val morningRecords: List<LucidMorningRecord> = emptyList()
    )

    private data class SoundPagingState(
        val events: List<SleepSoundEvent> = emptyList(),
        val isInitialLoading: Boolean = false,
        val isLoadingPage: Boolean = false,
        val hasMore: Boolean = false,
        val pendingWakeupEvents: List<SleepSoundEvent> = emptyList()
    )

    private data class SoundMetadataState(
        val config: SleepSoundMonitorConfig = SleepSoundMonitorConfig(),
        val summary: SleepSoundTimelineSummary = SleepSoundTimelineSummary(),
        val filteredCount: Int = 0,
        val usedStorageBytes: Long = 0L,
        val selectedCategory: SleepSoundCategory? = null,
        val starredOnly: Boolean = false
    )

    private data class SoundMonitorState(
        val config: SleepSoundMonitorConfig = SleepSoundMonitorConfig(),
        val events: List<SleepSoundEvent> = emptyList(),
        val summary: SleepSoundTimelineSummary = SleepSoundTimelineSummary(),
        val filteredCount: Int = 0,
        val selectedCategory: SleepSoundCategory? = null,
        val starredOnly: Boolean = false,
        val isInitialLoading: Boolean = false,
        val isLoadingPage: Boolean = false,
        val hasMore: Boolean = false,
        val usedStorageBytes: Long = 0L,
        val pendingWakeupEvents: List<SleepSoundEvent> = emptyList()
    )

    private val dialogStateFlow = combine(
        showConfirmDialog,
        confirmPlan,
        statusMessage,
        missingExactAlarmPermission
    ) { show, plan, msg, missing ->
        DialogState(show, plan, msg, missing)
    }

    private val realityStateFlow = if (realityCheckRepository != null) {
        combine(
            realityCheckRepository.configFlow,
            realityCheckRepository.challengesFlow,
            realityCheckRepository.todayScheduleFlow,
            realityCheckRepository.completedLogsFlow,
            realityCheckRepository.morningRecordsFlow
        ) { rcConfig, rcChallenges, rcSchedule, rcLogs, morning ->
            RealityState(
                config = rcConfig,
                challenges = rcChallenges,
                todaySchedule = rcSchedule,
                stats = RealityCheckPlanner.calculateStats(rcLogs),
                morningRecords = morning
            )
        }.flowOn(computeDispatcher)
    } else {
        flowOf(
            RealityState(
                config = RealityCheckConfig(),
                challenges = RealityCheckDefaults.DEFAULT_CHALLENGES,
                todaySchedule = emptyList(),
                stats = RealityCheckStats()
            )
        )
    }

    private val soundFilterPairFlow = combine(
        selectedSoundCategoryFilter,
        starredSoundOnlyFilter
    ) { cat, starred -> cat to starred }
        .distinctUntilChanged()

    private val filteredCountFlow = if (sleepSoundRepository != null) {
        soundFilterPairFlow.flatMapLatest { (category, starredOnly) ->
            sleepSoundRepository.observeFilteredCount(category, starredOnly)
        }.distinctUntilChanged()
    } else {
        flowOf(0)
    }

    private val soundMetadataFlow = if (sleepSoundRepository != null) {
        combine(
            sleepSoundRepository.configFlow,
            sleepSoundRepository.summaryFlow,
            filteredCountFlow,
            sleepSoundRepository.totalStorageBytesFlow,
            soundFilterPairFlow
        ) { config, summary, filteredCount, storageBytes, filterPair ->
            SoundMetadataState(
                config = config,
                summary = summary,
                filteredCount = filteredCount,
                usedStorageBytes = storageBytes,
                selectedCategory = filterPair.first,
                starredOnly = filterPair.second
            )
        }.flowOn(computeDispatcher)
    } else {
        flowOf(SoundMetadataState())
    }

    private val soundPagingFlow = combine(
        pagedSoundEvents,
        isSoundDataLoading,
        isLoadingSoundPage,
        hasMoreSoundEvents,
        pendingWakeupReviewEvents
    ) { events, loading, loadingPage, hasMore, wakeup ->
        SoundPagingState(
            events = events,
            isInitialLoading = loading,
            isLoadingPage = loadingPage,
            hasMore = hasMore,
            pendingWakeupEvents = wakeup
        )
    }

    private val soundMonitorStateFlow = if (sleepSoundRepository != null) {
        combine(
            soundMetadataFlow,
            soundPagingFlow
        ) { meta, paging ->
            SoundMonitorState(
                config = meta.config,
                events = paging.events,
                summary = meta.summary,
                filteredCount = meta.filteredCount,
                selectedCategory = meta.selectedCategory,
                starredOnly = meta.starredOnly,
                isInitialLoading = paging.isInitialLoading,
                isLoadingPage = paging.isLoadingPage,
                hasMore = paging.hasMore,
                usedStorageBytes = meta.usedStorageBytes,
                pendingWakeupEvents = paging.pendingWakeupEvents
            )
        }
            .distinctUntilChanged()
            .flowOn(computeDispatcher)
    } else {
        flowOf(SoundMonitorState())
    }

    // Decoupled from summary/filter/paging so 300 ms dB meter ticks never recompute heavy state
    private val soundLiveRuntimeFlow = combine(
        SleepSoundMonitorService.runtimeState,
        playingSoundEventId
    ) { runtime, playingId ->
        runtime to playingId
    }.distinctUntilChanged()

    private val nightBaseFlow = combine(
        repository.configFlow,
        repository.sessionFlow,
        clockTicker,
        LucidAlarmService.isRingingFlow,
        dialogStateFlow
    ) { config, session, now, isRinging, dialog ->
        LucidNightUiState(
            config = config,
            session = session,
            previewPlan = LucidNightPlanner.buildPreviewPlan(now, config),
            nowMillis = now,
            isRinging = isRinging,
            showConfirmDialog = dialog.showConfirm,
            confirmPlan = dialog.confirmPlan,
            statusMessage = dialog.message,
            missingExactAlarmPermission = dialog.missingExact
        )
    }.flowOn(computeDispatcher)

    val uiState: StateFlow<LucidNightUiState> = combine(
        nightBaseFlow,
        realityStateFlow,
        soundMonitorStateFlow,
        soundLiveRuntimeFlow,
        repository.lastSelectedTabFlow
    ) { base, reality, sound, liveRuntime, lastTab ->
        base.copy(
            realityConfig = reality.config,
            realityChallenges = reality.challenges,
            todayRealitySchedule = reality.todaySchedule,
            realityStats = reality.stats,
            morningRecords = reality.morningRecords,
            soundMonitorConfig = sound.config,
            soundEvents = sound.events,
            filteredSoundEvents = sound.events,
            soundTimelineSummary = sound.summary,
            totalSoundEventsCount = sound.summary.totalCount,
            filteredSoundEventsCount = sound.filteredCount,
            hasMoreSoundEvents = sound.hasMore,
            isSoundDataLoading = sound.isInitialLoading,
            isLoadingSoundPage = sound.isLoadingPage,
            selectedSoundCategoryFilter = sound.selectedCategory,
            starredSoundOnlyFilter = sound.starredOnly,
            soundRuntimeState = liveRuntime.first,
            playingSoundEventId = liveRuntime.second,
            usedSoundStorageBytes = sound.usedStorageBytes,
            pendingWakeupReviewEvents = sound.pendingWakeupEvents,
            selectedTab = lastTab
        )
    }
        .flowOn(computeDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = LucidNightUiState(
                isSoundDataLoading = sleepSoundRepository != null
            )
        )

    fun selectTab(tab: LucidNightTab) {
        viewModelScope.launch(ioDispatcher) {
            repository.setLastSelectedTab(tab)
        }
    }

    fun setSleepLatencyMinutes(minutes: Int) {
        viewModelScope.launch(ioDispatcher) {
            repository.updateConfig {
                it.copy(sleepLatencyMinutes = minutes.coerceIn(0, 120))
            }
        }
    }

    fun setFirstDelayMinutes(minutes: Int) {
        viewModelScope.launch(ioDispatcher) {
            repository.updateConfig {
                it.copy(firstDelayMinutes = minutes.coerceIn(30, 540))
            }
        }
    }

    fun setMaxWakeups(count: Int) {
        viewModelScope.launch(ioDispatcher) {
            repository.updateConfig {
                it.copy(maxWakeups = count.coerceIn(1, 3))
            }
        }
    }

    fun setFinalWakeTime(hour: Int, minute: Int) {
        viewModelScope.launch(ioDispatcher) {
            repository.updateConfig {
                it.copy(
                    finalWakeHour = hour.coerceIn(0, 23),
                    finalWakeMinute = minute.coerceIn(0, 59)
                )
            }
        }
    }

    fun setRealityChecksEnabled(enabled: Boolean) {
        val repo = realityCheckRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.updateConfig { it.copy(enabled = enabled) }
            realityCheckScheduler?.syncTodayScheduleAndAlarms(
                repository = repo,
                forceRegenerate = enabled
            )
        }
    }

    fun setRealitySleepModeEnabled(enabled: Boolean) {
        val repo = realityCheckRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.updateConfig { it.copy(sleepModeEnabled = enabled) }
        }
    }

    fun setRealityDailyCount(count: Int) {
        val repo = realityCheckRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            val updated = repo.updateConfig {
                it.copy(
                    dailyCount = count.coerceIn(
                        RealityCheckConfig.MIN_DAILY_COUNT,
                        RealityCheckConfig.MAX_DAILY_COUNT
                    )
                )
            }
            if (updated.enabled) {
                realityCheckScheduler?.syncTodayScheduleAndAlarms(
                    repository = repo,
                    forceRegenerate = true
                )
            }
        }
    }

    fun setRealityStartTime(hour: Int, minute: Int) {
        val repo = realityCheckRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            val updated = repo.updateConfig {
                it.copy(startHour = hour, startMinute = minute)
            }
            if (updated.enabled) {
                realityCheckScheduler?.syncTodayScheduleAndAlarms(
                    repository = repo,
                    forceRegenerate = true
                )
            }
        }
    }

    fun setRealityEndTime(hour: Int, minute: Int) {
        val repo = realityCheckRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            val updated = repo.updateConfig {
                it.copy(endHour = hour, endMinute = minute)
            }
            if (updated.enabled) {
                realityCheckScheduler?.syncTodayScheduleAndAlarms(
                    repository = repo,
                    forceRegenerate = true
                )
            }
        }
    }

    fun addRealityChallenge(text: String) {
        val repo = realityCheckRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.addChallenge(text)
        }
    }

    fun updateRealityChallenge(id: String, text: String) {
        val repo = realityCheckRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.updateChallenge(id, text)
        }
    }

    fun deleteRealityChallenge(id: String) {
        val repo = realityCheckRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.deleteChallenge(id)
        }
    }

    fun restoreDefaultRealityChallenges() {
        val repo = realityCheckRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.restoreDefaultChallenges()
        }
    }

    fun setSoundMonitorEnabled(enabled: Boolean, context: Context? = null) {
        val repo = sleepSoundRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.updateConfig { it.copy(enabled = enabled) }
            if (!enabled && context != null) {
                withContext(Dispatchers.Main.immediate) {
                    SleepSoundMonitorService.stopMonitor(context)
                }
            } else if (enabled && context != null) {
                val session = repository.getSession()
                if (session.isActive && SleepSoundMonitorService.hasMicrophonePermission(context)) {
                    val cfg = repo.getConfig()
                    withContext(Dispatchers.Main.immediate) {
                        SleepSoundMonitorService.startMonitor(
                            context = context,
                            delayMinutes = cfg.startDelayMinutes,
                            finalDeadlineMillis = session.finalDeadlineMillis
                        )
                    }
                }
            }
        }
    }

    fun setSoundStartDelayMinutes(minutes: Int) {
        val repo = sleepSoundRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.updateConfig {
                it.copy(
                    startDelayMinutes = minutes.coerceIn(
                        SleepSoundMonitorConfig.MIN_START_DELAY_MINUTES,
                        SleepSoundMonitorConfig.MAX_START_DELAY_MINUTES
                    )
                )
            }
        }
    }

    fun setSoundSensitivity(sensitivity: SleepMonitorSensitivity) {
        val repo = sleepSoundRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.updateConfig { it.copy(sensitivity = sensitivity) }
        }
    }

    fun setSoundClipDurationSeconds(seconds: Int) {
        val repo = sleepSoundRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.updateConfig {
                it.copy(
                    clipDurationSeconds = seconds.coerceIn(
                        SleepSoundMonitorConfig.MIN_CLIP_DURATION_SECONDS,
                        SleepSoundMonitorConfig.MAX_CLIP_DURATION_SECONDS
                    )
                )
            }
        }
    }

    fun stopSoundMonitorService(context: Context) {
        SleepSoundMonitorService.stopMonitor(context)
    }

    fun toggleSoundEventStar(eventId: String, currentStarred: Boolean) {
        val repo = sleepSoundRepository ?: return
        val newStarred = !currentStarred
        // Optimistic update on already-loaded page without reloading 2,000 rows
        pagedSoundEvents.update { current ->
            if (starredSoundOnlyFilter.value && !newStarred) {
                current.filterNot { it.id == eventId }
            } else {
                current.map { if (it.id == eventId) it.copy(starred = newStarred) else it }
            }
        }
        pendingWakeupReviewEvents.update { current ->
            if (newStarred) {
                current.filterNot { it.id == eventId }
            } else {
                current
            }
        }
        viewModelScope.launch(ioDispatcher) {
            repo.toggleStar(eventId, newStarred)
            if (!newStarred) {
                pendingWakeupReviewEvents.value = repo.getPendingWakeupReviewEvents(limit = WAKEUP_PREVIEW_LIMIT)
            }
        }
    }

    fun deleteSoundEvent(eventId: String) {
        val repo = sleepSoundRepository ?: return
        if (playingSoundEventId.value == eventId) {
            stopAudioPlayback()
        }
        pagedSoundEvents.update { current ->
            val updated = current.filterNot { it.id == eventId }
            if (updated.size != current.size && currentSoundOffset > 0) {
                currentSoundOffset--
            }
            updated
        }
        pendingWakeupReviewEvents.update { current ->
            current.filterNot { it.id == eventId }
        }
        viewModelScope.launch(ioDispatcher) {
            repo.deleteEvent(eventId)
        }
    }

    fun setSoundRetentionPolicy(policy: SleepSoundRetentionPolicy) {
        val repo = sleepSoundRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.updateConfig { it.copy(retentionPolicy = policy) }
            val plan = repo.runAutoCleanup()
            if (plan.eventsToDelete.isNotEmpty()) {
                refreshFirstSoundPage()
                refreshPendingWakeupPreview()
            }
        }
    }

    fun setSoundMaxStorageMb(maxMb: Int) {
        val repo = sleepSoundRepository ?: return
        val clamped = maxMb.coerceIn(
            SleepSoundMonitorConfig.MIN_MAX_STORAGE_MB,
            SleepSoundMonitorConfig.MAX_MAX_STORAGE_MB
        )
        viewModelScope.launch(ioDispatcher) {
            repo.updateConfig { it.copy(maxStorageMb = clamped) }
            val plan = repo.runAutoCleanup()
            if (plan.eventsToDelete.isNotEmpty()) {
                refreshFirstSoundPage()
                refreshPendingWakeupPreview()
            }
        }
    }

    fun setSoundDeleteUnmarkedAfterWake(enabled: Boolean) {
        val repo = sleepSoundRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.updateConfig {
                it.copy(
                    deleteUnmarkedAfterWake = enabled,
                    pendingWakeCleanupNightEndedAtMillis = if (enabled) it.pendingWakeCleanupNightEndedAtMillis else 0L,
                    pendingWakeCleanupDeadlineMillis = if (enabled) it.pendingWakeCleanupDeadlineMillis else 0L
                )
            }
            pendingWakeupReviewEvents.value = if (enabled) {
                repo.getPendingWakeupReviewEvents(limit = WAKEUP_PREVIEW_LIMIT)
            } else {
                emptyList()
            }
        }
    }

    fun deleteAllSoundEvents() {
        val repo = sleepSoundRepository ?: return
        stopAudioPlayback()
        viewModelScope.launch(ioDispatcher) {
            val count = repo.deleteAllEvents()
            pagedSoundEvents.value = emptyList()
            pendingWakeupReviewEvents.value = emptyList()
            hasMoreSoundEvents.value = false
            currentSoundOffset = 0
            statusMessage.value = if (count > 0) {
                "Se eliminaron $count fragmentos de audio."
            } else {
                "No había fragmentos para eliminar."
            }
        }
    }

    fun refreshSoundStorageUsage() {
        // Storage usage is now observed reactively from SQL SUM(fileSizeBytes).
        // Kept as a no-op/backfill trigger for legacy callers.
        val repo = sleepSoundRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.backfillMissingFileSizesIfNeeded(batchSize = 250)
        }
    }

    fun selectSoundCategoryFilter(category: SleepSoundCategory?) {
        selectedSoundCategoryFilter.value = if (selectedSoundCategoryFilter.value == category) {
            null
        } else {
            category
        }
    }

    fun toggleStarredSoundFilter() {
        starredSoundOnlyFilter.value = !starredSoundOnlyFilter.value
    }

    fun togglePlaySoundEvent(event: SleepSoundEvent) {
        if (playingSoundEventId.value == event.id) {
            stopAudioPlayback()
            return
        }
        stopAudioPlayback()
        if (event.audioFilePath.isBlank()) {
            statusMessage.value = "El archivo de audio no está disponible."
            return
        }
        val token = playbackToken.incrementAndGet()
        playingSoundEventId.value = event.id
        preparePlaybackJob = viewModelScope.launch {
            val fileExists = withContext(ioDispatcher) {
                runCatching {
                    val f = File(event.audioFilePath)
                    f.exists() && f.isFile
                }.getOrDefault(false)
            }
            if (token != playbackToken.get()) return@launch
            if (!fileExists) {
                playingSoundEventId.value = null
                statusMessage.value = "El archivo de audio no está disponible."
                return@launch
            }

            val player = runCatching {
                MediaPlayer().apply {
                    setDataSource(event.audioFilePath)
                    setOnPreparedListener { prepared ->
                        if (token == playbackToken.get()) {
                            runCatching { prepared.start() }
                                .onFailure {
                                    stopAudioPlayback()
                                    statusMessage.value = "No se pudo reproducir el fragmento."
                                }
                        } else {
                            runCatching { prepared.release() }
                        }
                    }
                    setOnCompletionListener {
                        if (token == playbackToken.get()) {
                            stopAudioPlayback()
                        }
                    }
                    setOnErrorListener { _, _, _ ->
                        if (token == playbackToken.get()) {
                            stopAudioPlayback()
                            statusMessage.value = "No se pudo reproducir el fragmento."
                        }
                        true
                    }
                    prepareAsync()
                }
            }.getOrNull()

            if (player != null) {
                if (token == playbackToken.get()) {
                    mediaPlayer = player
                } else {
                    runCatching { player.release() }
                }
            } else if (token == playbackToken.get()) {
                playingSoundEventId.value = null
                statusMessage.value = "No se pudo abrir el fragmento de audio."
            }
        }
    }

    private fun stopAudioPlayback() {
        playbackToken.incrementAndGet()
        preparePlaybackJob?.cancel()
        preparePlaybackJob = null
        val oldPlayer = mediaPlayer
        mediaPlayer = null
        playingSoundEventId.value = null
        if (oldPlayer != null) {
            runCatching { oldPlayer.stop() }
            runCatching { oldPlayer.release() }
        }
    }

    fun requestStartConfirmation() {
        statusMessage.value = null
        if (!scheduler.canScheduleExactAlarms()) {
            missingExactAlarmPermission.value = true
            statusMessage.value =
                "Concede el permiso de alarmas exactas para programar los despertares con precisión."
            return
        }
        missingExactAlarmPermission.value = false
        val now = System.currentTimeMillis()
        confirmPlan.value = LucidNightPlanner.buildPreviewPlan(now, uiState.value.config)
        showConfirmDialog.value = true
    }

    fun dismissConfirmation() {
        showConfirmDialog.value = false
        confirmPlan.value = null
    }

    fun confirmAndStartNight(context: Context? = null) {
        viewModelScope.launch(ioDispatcher) {
            val bedTimeMillis = confirmPlan.value?.bedTimeMillis ?: System.currentTimeMillis()
            val config = repository.getConfig()
            val newSession = LucidNightPlanner.startSession(bedTimeMillis, config)

            when (val result = scheduler.scheduleAlarmClock(newSession.nextAlarmAtMillis)) {
                is AlarmScheduleResult.Scheduled -> {
                    repository.saveSession(newSession)
                    showConfirmDialog.value = false
                    confirmPlan.value = null
                    missingExactAlarmPermission.value = false
                    statusMessage.value = null
                    val soundCfg = sleepSoundRepository?.getConfig()
                    val shouldAutoMonitor = soundCfg?.autoStartWithLucidNight == true
                    val coord = microphoneCoordinator ?: context?.let { MicrophoneCoordinator.getInstance(it) }
                    coord?.onNightStarted(
                        monitorEnabled = shouldAutoMonitor,
                        startDelayMinutes = soundCfg?.startDelayMinutes ?: 0,
                        finalDeadlineMillis = newSession.finalDeadlineMillis,
                        nowMillis = bedTimeMillis
                    )
                    if (context != null && shouldAutoMonitor) {
                        if (SleepSoundMonitorService.hasMicrophonePermission(context)) {
                            withContext(Dispatchers.Main.immediate) {
                                SleepSoundMonitorService.startMonitor(
                                    context = context,
                                    delayMinutes = soundCfg.startDelayMinutes,
                                    finalDeadlineMillis = newSession.finalDeadlineMillis,
                                    isStandalone = false
                                )
                            }
                        } else {
                            statusMessage.value =
                                "Noche lúcida iniciada, pero falta permiso de micrófono para el monitor de sonidos."
                        }
                    }
                }
                AlarmScheduleResult.ExactAlarmPermissionMissing -> {
                    showConfirmDialog.value = false
                    missingExactAlarmPermission.value = true
                    statusMessage.value =
                        "Falta el permiso de alarma exacta. Actívalo para iniciar Noche lúcida."
                }
                is AlarmScheduleResult.Failed -> {
                    showConfirmDialog.value = false
                    statusMessage.value = result.reason
                }
            }
        }
    }

    fun backToSleep(
        context: Context? = null,
        stopRinging: () -> Unit
    ) {
        viewModelScope.launch {
            stopRinging()
            val currentSession = withContext(ioDispatcher) { repository.getSession() }
            val now = System.currentTimeMillis()
            val nextSession = LucidNightPlanner.scheduleBackToSleep(currentSession, now)
            if (nextSession == null) {
                scheduler.cancelScheduledAlarm()
                withContext(ioDispatcher) {
                    if (currentSession.isActive) {
                        realityCheckRepository?.recordMorningEntry(
                            LucidMorningRecord(
                                nightStartMillis = currentSession.bedTimeMillis,
                                recordedAtMillis = now,
                                wakeupCount = currentSession.currentWakeupIndex,
                                summary = "Límite de despertar alcanzado"
                            )
                        )
                    }
                    repository.clearSession()
                    val coord = microphoneCoordinator ?: context?.let { MicrophoneCoordinator.getInstance(it) }
                    coord?.onFinishNight()
                    sleepSoundRepository?.markWakeupReviewWindowIfNeeded(now)
                }
                refreshPendingWakeupPreview()
                if (context != null) {
                    SleepSoundMonitorService.stopMonitor(context)
                }
                statusMessage.value = "Se alcanzó la hora límite de despertar final."
                return@launch
            }
            when (val result = scheduler.scheduleAlarmClock(nextSession.nextAlarmAtMillis)) {
                is AlarmScheduleResult.Scheduled -> {
                    val coordState = withContext(ioDispatcher) {
                        repository.saveSession(nextSession)
                        val cfg = sleepSoundRepository?.getConfig()
                        val shouldAutoMonitor = cfg?.autoStartWithLucidNight == true
                        val coord = microphoneCoordinator ?: context?.let { MicrophoneCoordinator.getInstance(it) }
                        val stateAfter = coord?.onBackToSleep(
                            sleepLatencyMinutes = nextSession.sleepLatencyMinutes,
                            finalDeadlineMillis = nextSession.finalDeadlineMillis,
                            monitorEnabled = shouldAutoMonitor,
                            nowMillis = now
                        )
                        Triple(cfg, shouldAutoMonitor, stateAfter?.standaloneMonitorActive == true)
                    }
                    val (_, shouldAutoMonitor, hasStandalone) = coordState
                    if (context != null && (shouldAutoMonitor || hasStandalone) &&
                        SleepSoundMonitorService.hasMicrophonePermission(context)
                    ) {
                        SleepSoundMonitorService.startMonitor(
                            context = context,
                            delayMinutes = nextSession.sleepLatencyMinutes,
                            finalDeadlineMillis = nextSession.finalDeadlineMillis,
                            isStandalone = hasStandalone && !shouldAutoMonitor
                        )
                    }
                    statusMessage.value = null
                }
                AlarmScheduleResult.ExactAlarmPermissionMissing -> {
                    missingExactAlarmPermission.value = true
                    statusMessage.value = "Concede el permiso de alarma exacta para reprogramar."
                }
                is AlarmScheduleResult.Failed -> {
                    statusMessage.value = result.reason
                }
            }
        }
    }

    fun finishNight(
        context: Context? = null,
        stopRinging: () -> Unit
    ) {
        viewModelScope.launch {
            stopRinging()
            val now = System.currentTimeMillis()
            withContext(ioDispatcher) {
                val session = repository.getSession()
                if (session.isActive) {
                    realityCheckRepository?.recordMorningEntry(
                        LucidMorningRecord(
                            nightStartMillis = session.bedTimeMillis,
                            recordedAtMillis = now,
                            wakeupCount = session.currentWakeupIndex,
                            summary = "Noche lúcida finalizada"
                        )
                    )
                }
                scheduler.cancelScheduledAlarm()
                repository.clearSession()
                val coord = microphoneCoordinator ?: context?.let { MicrophoneCoordinator.getInstance(it) }
                coord?.onFinishNight()
                val keepStandalone = coord?.currentState()?.standaloneMonitorActive == true
                sleepSoundRepository?.markWakeupReviewWindowIfNeeded(now)
                keepStandalone
            }
            refreshPendingWakeupPreview()
            if (context != null) {
                val coord = microphoneCoordinator ?: MicrophoneCoordinator.getInstance(context)
                if (!coord.currentState().standaloneMonitorActive) {
                    SleepSoundMonitorService.stopMonitor(context, stopStandalone = false)
                }
            }
            showConfirmDialog.value = false
            confirmPlan.value = null
            statusMessage.value = "Noche lúcida finalizada."
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    override fun onCleared() {
        stopAudioPlayback()
        super.onCleared()
    }

    companion object {
        const val SOUND_PAGE_SIZE = SleepSoundRepository.DEFAULT_PAGE_SIZE // 20
        private const val WAKEUP_PREVIEW_LIMIT = 5

        fun factory(
            repository: LucidNightRepository,
            scheduler: LucidAlarmScheduler,
            realityCheckRepository: RealityCheckRepository? = null,
            realityCheckScheduler: RealityCheckScheduler? = null,
            sleepSoundRepository: SleepSoundRepository? = null,
            microphoneCoordinator: MicrophoneCoordinator? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return LucidNightViewModel(
                    repository = repository,
                    scheduler = scheduler,
                    realityCheckRepository = realityCheckRepository,
                    realityCheckScheduler = realityCheckScheduler,
                    sleepSoundRepository = sleepSoundRepository,
                    microphoneCoordinator = microphoneCoordinator
                ) as T
            }
        }
    }
}
