package com.example.ui.lucid

import android.content.Context
import android.media.MediaPlayer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.SleepSoundRepository
import com.example.domain.model.DuplicateNoiseCleanupSummary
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.concurrent.atomic.AtomicLong

data class SoundMonitorUiState(
    val config: SleepSoundMonitorConfig = SleepSoundMonitorConfig(),
    val runtimeState: SleepMonitorRuntimeState = SleepMonitorRuntimeState(),
    val summary: SleepSoundTimelineSummary = SleepSoundTimelineSummary(),
    val pagedEvents: List<SleepSoundEvent> = emptyList(),
    val totalEventsCount: Int = 0,
    val eventsTonightCount: Int = 0,
    val filteredEventsCount: Int = 0,
    val hasMoreEvents: Boolean = false,
    val isInitialLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val selectedCategoryFilter: SleepSoundCategory? = null,
    val starredOnlyFilter: Boolean = false,
    val playingEventId: String? = null,
    val usedStorageBytes: Long = 0L,
    val pendingWakeupReviewEvents: List<SleepSoundEvent> = emptyList(),
    val noiseCleanupPreview: DuplicateNoiseCleanupSummary? = null,
    val isAnalyzingNoiseCleanup: Boolean = false,
    val statusMessage: String? = null,
    val nowMillis: Long = System.currentTimeMillis()
) {
    val hasExcessiveEventsTonight: Boolean
        get() = runtimeState.excessiveEventsWarning ||
            eventsTonightCount >= SleepSoundMonitorConfig.EXCESSIVE_EVENTS_PER_NIGHT_THRESHOLD ||
            runtimeState.clipsThisHour >= config.maxClipsPerHour
}

@OptIn(ExperimentalCoroutinesApi::class)
class SoundMonitorViewModel(
    private val sleepSoundRepository: SleepSoundRepository,
    private val microphoneCoordinator: MicrophoneCoordinator? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val selectedCategoryFilter = MutableStateFlow<SleepSoundCategory?>(null)
    private val starredOnlyFilter = MutableStateFlow(false)
    private val playingEventId = MutableStateFlow<String?>(null)
    private val statusMessage = MutableStateFlow<String?>(null)

    private val pagedEvents = MutableStateFlow<List<SleepSoundEvent>>(emptyList())
    private val isInitialLoading = MutableStateFlow(true)
    private val isLoadingMore = MutableStateFlow(false)
    private val hasMoreEvents = MutableStateFlow(false)
    private val eventsTonightCount = MutableStateFlow(0)
    private val pendingWakeupReviewEvents = MutableStateFlow<List<SleepSoundEvent>>(emptyList())

    private val noiseCleanupPreview = MutableStateFlow<DuplicateNoiseCleanupSummary?>(null)
    private val isAnalyzingNoiseCleanup = MutableStateFlow(false)

    private var currentOffset: Int = 0
    private var pageLoadJob: Job? = null
    private val pageGeneration = AtomicLong(0L)

    private var mediaPlayer: MediaPlayer? = null
    private var preparePlaybackJob: Job? = null
    private val playbackToken = AtomicLong(0L)

    init {
        observeFiltersAndReload()
        viewModelScope.launch(ioDispatcher) {
            runCatching {
                sleepSoundRepository.backfillMissingFileSizesIfNeeded(batchSize = 250)
                val cleanupPlan = sleepSoundRepository.runAutoCleanup()
                if (cleanupPlan.eventsToDelete.isNotEmpty()) {
                    refreshFirstPage()
                    refreshPendingWakeupPreview()
                }
                refreshTonightCount()
            }
        }
    }

    private fun observeFiltersAndReload() {
        viewModelScope.launch(ioDispatcher) {
            combine(
                selectedCategoryFilter,
                starredOnlyFilter,
                sleepSoundRepository.summaryFlow.map { it.totalCount }.distinctUntilChanged()
            ) { category, starredOnly, totalCount ->
                Triple(category, starredOnly, totalCount)
            }
                .distinctUntilChanged()
                .collect { (category, starredOnly, _) ->
                    loadPageInternal(category = category, starredOnly = starredOnly, reset = true)
                    refreshPendingWakeupPreview()
                    refreshTonightCount()
                }
        }
    }

    private suspend fun refreshTonightCount() {
        val sinceMillis = computeStartOfCurrentNightMillis(System.currentTimeMillis())
        eventsTonightCount.value = sleepSoundRepository.getEventsCountSince(sinceMillis)
    }

    private fun refreshPendingWakeupPreview() {
        viewModelScope.launch(ioDispatcher) {
            pendingWakeupReviewEvents.value =
                sleepSoundRepository.getPendingWakeupReviewEvents(limit = WAKEUP_PREVIEW_LIMIT)
        }
    }

    private fun refreshFirstPage() {
        loadPageInternal(
            category = selectedCategoryFilter.value,
            starredOnly = starredOnlyFilter.value,
            reset = true
        )
    }

    fun loadNextPage() {
        if (isLoadingMore.value || !hasMoreEvents.value) return
        loadPageInternal(
            category = selectedCategoryFilter.value,
            starredOnly = starredOnlyFilter.value,
            reset = false
        )
    }

    private fun loadPageInternal(
        category: SleepSoundCategory?,
        starredOnly: Boolean,
        reset: Boolean
    ) {
        val generation = pageGeneration.incrementAndGet()
        pageLoadJob?.cancel()
        pageLoadJob = viewModelScope.launch(ioDispatcher) {
            val offset = if (reset) 0 else currentOffset
            if (reset) {
                isInitialLoading.value = pagedEvents.value.isEmpty()
            } else {
                isLoadingMore.value = true
            }
            try {
                val fetched = sleepSoundRepository.getTimelinePage(
                    selectedCategory = category,
                    starredOnly = starredOnly,
                    limit = PAGE_SIZE + 1,
                    offset = offset
                )
                if (generation != pageGeneration.get()) return@launch
                val hasMore = fetched.size > PAGE_SIZE
                val pageItems = if (hasMore) fetched.subList(0, PAGE_SIZE) else fetched
                if (reset) {
                    pagedEvents.value = pageItems
                    currentOffset = pageItems.size
                } else {
                    val existingIds = pagedEvents.value.asSequence().map { it.id }.toHashSet()
                    val deduped = pageItems.filter { it.id !in existingIds }
                    pagedEvents.value = pagedEvents.value + deduped
                    currentOffset = offset + pageItems.size
                }
                hasMoreEvents.value = hasMore
            } finally {
                if (generation == pageGeneration.get()) {
                    isInitialLoading.value = false
                    isLoadingMore.value = false
                }
            }
        }
    }

    private val filterPairFlow = combine(
        selectedCategoryFilter,
        starredOnlyFilter
    ) { cat, starred -> cat to starred }.distinctUntilChanged()

    private val filteredCountFlow = filterPairFlow.flatMapLatest { (cat, starred) ->
        sleepSoundRepository.observeFilteredCount(cat, starred)
    }.distinctUntilChanged()

    private data class MetadataBundle(
        val config: SleepSoundMonitorConfig,
        val summary: SleepSoundTimelineSummary,
        val filteredCount: Int,
        val storageBytes: Long,
        val filterPair: Pair<SleepSoundCategory?, Boolean>
    )

    private data class PagingBundle(
        val events: List<SleepSoundEvent>,
        val loading: Boolean,
        val loadingMore: Boolean,
        val hasMore: Boolean,
        val wakeupPreview: List<SleepSoundEvent>
    )

    private data class DialogBundle(
        val tonightCount: Int,
        val noisePreview: DuplicateNoiseCleanupSummary?,
        val analyzingNoise: Boolean,
        val message: String?
    )

    private val metadataFlow = combine(
        sleepSoundRepository.configFlow,
        sleepSoundRepository.summaryFlow,
        filteredCountFlow,
        sleepSoundRepository.totalStorageBytesFlow,
        filterPairFlow
    ) { cfg, summary, filteredCount, storage, filter ->
        MetadataBundle(cfg, summary, filteredCount, storage, filter)
    }.flowOn(computeDispatcher)

    private val pagingFlow = combine(
        pagedEvents,
        isInitialLoading,
        isLoadingMore,
        hasMoreEvents,
        pendingWakeupReviewEvents
    ) { events, loading, loadingMore, hasMore, wakeup ->
        PagingBundle(events, loading, loadingMore, hasMore, wakeup)
    }

    private val dialogFlow = combine(
        eventsTonightCount,
        noiseCleanupPreview,
        isAnalyzingNoiseCleanup,
        statusMessage
    ) { tonight, preview, analyzing, msg ->
        DialogBundle(tonight, preview, analyzing, msg)
    }

    private val liveRuntimeFlow = combine(
        SleepSoundMonitorService.runtimeState,
        playingEventId
    ) { runtime, playingId -> runtime to playingId }.distinctUntilChanged()

    val uiState: StateFlow<SoundMonitorUiState> = combine(
        metadataFlow,
        pagingFlow,
        dialogFlow,
        liveRuntimeFlow
    ) { meta, paging, dialog, live ->
        SoundMonitorUiState(
            config = meta.config,
            runtimeState = live.first,
            summary = meta.summary,
            pagedEvents = paging.events,
            totalEventsCount = meta.summary.totalCount,
            eventsTonightCount = maxOf(dialog.tonightCount, live.first.clipsCapturedTonight),
            filteredEventsCount = meta.filteredCount,
            hasMoreEvents = paging.hasMore,
            isInitialLoading = paging.loading,
            isLoadingMore = paging.loadingMore,
            selectedCategoryFilter = meta.filterPair.first,
            starredOnlyFilter = meta.filterPair.second,
            playingEventId = live.second,
            usedStorageBytes = meta.storageBytes,
            pendingWakeupReviewEvents = paging.wakeupPreview,
            noiseCleanupPreview = dialog.noisePreview,
            isAnalyzingNoiseCleanup = dialog.analyzingNoise,
            statusMessage = dialog.message,
            nowMillis = System.currentTimeMillis()
        )
    }
        .flowOn(computeDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SoundMonitorUiState()
        )

    fun startStandaloneMonitor(context: Context) {
        if (!SleepSoundMonitorService.hasMicrophonePermission(context)) {
            statusMessage.value = "Concede el permiso de micrófono para iniciar el monitor."
            return
        }
        viewModelScope.launch(ioDispatcher) {
            val cfg = sleepSoundRepository.getConfig()
            val now = System.currentTimeMillis()
            val endAt = cfg.computeNextEndTimeMillis(now)
            val delayMins = cfg.standaloneStartDelayMinutes.coerceIn(
                SleepSoundMonitorConfig.MIN_STANDALONE_DELAY_MINUTES,
                SleepSoundMonitorConfig.MAX_STANDALONE_DELAY_MINUTES
            )
            val coord = microphoneCoordinator ?: MicrophoneCoordinator.getInstance(context)
            coord.onStandaloneMonitorStarted(
                startDelayMinutes = delayMins,
                endAtMillis = endAt,
                nowMillis = now
            )
            withContext(Dispatchers.Main.immediate) {
                SleepSoundMonitorService.startMonitor(
                    context = context,
                    delayMinutes = delayMins,
                    finalDeadlineMillis = endAt,
                    isStandalone = true
                )
            }
            statusMessage.value = if (delayMins > 0) {
                "Monitor programado para iniciar en $delayMins min."
            } else {
                "Monitor de sonidos iniciado."
            }
        }
    }

    fun stopStandaloneMonitor(context: Context) {
        val coord = microphoneCoordinator ?: MicrophoneCoordinator.getInstance(context)
        coord.onStandaloneMonitorStopped()
        SleepSoundMonitorService.stopMonitor(context, stopStandalone = true)
        statusMessage.value = "Monitor de sonidos detenido."
    }

    fun setStandaloneStartDelayMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(
            SleepSoundMonitorConfig.MIN_STANDALONE_DELAY_MINUTES,
            SleepSoundMonitorConfig.MAX_STANDALONE_DELAY_MINUTES
        )
        viewModelScope.launch(ioDispatcher) {
            sleepSoundRepository.updateConfig { it.copy(standaloneStartDelayMinutes = clamped) }
        }
    }

    fun setEndTimeEnabled(enabled: Boolean) {
        viewModelScope.launch(ioDispatcher) {
            sleepSoundRepository.updateConfig { it.copy(endTimeEnabled = enabled) }
        }
    }

    fun setEndTime(hour: Int, minute: Int) {
        viewModelScope.launch(ioDispatcher) {
            sleepSoundRepository.updateConfig {
                it.copy(
                    endTimeEnabled = true,
                    endHour = hour.coerceIn(0, 23),
                    endMinute = minute.coerceIn(0, 59)
                )
            }
        }
    }

    fun setAutoStartWithLucidNight(enabled: Boolean) {
        viewModelScope.launch(ioDispatcher) {
            sleepSoundRepository.updateConfig {
                it.copy(
                    autoStartWithLucidNight = enabled,
                    enabled = enabled
                )
            }
        }
    }

    fun setSensitivity(sensitivity: SleepMonitorSensitivity) {
        viewModelScope.launch(ioDispatcher) {
            sleepSoundRepository.updateConfig { it.copy(sensitivity = sensitivity) }
        }
    }

    fun setClipDurationSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(
            SleepSoundMonitorConfig.MIN_CLIP_DURATION_SECONDS,
            SleepSoundMonitorConfig.MAX_CLIP_DURATION_SECONDS
        )
        viewModelScope.launch(ioDispatcher) {
            sleepSoundRepository.updateConfig { it.copy(clipDurationSeconds = clamped) }
        }
    }

    fun setMinPauseBetweenClipsSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(
            SleepSoundMonitorConfig.MIN_PAUSE_SECONDS,
            SleepSoundMonitorConfig.MAX_PAUSE_SECONDS
        )
        viewModelScope.launch(ioDispatcher) {
            sleepSoundRepository.updateConfig { it.copy(minPauseBetweenClipsSeconds = clamped) }
        }
    }

    fun setMaxClipsPerHour(maxPerHour: Int) {
        val clamped = maxPerHour.coerceIn(
            SleepSoundMonitorConfig.MIN_CLIPS_PER_HOUR,
            SleepSoundMonitorConfig.MAX_CLIPS_PER_HOUR
        )
        viewModelScope.launch(ioDispatcher) {
            sleepSoundRepository.updateConfig { it.copy(maxClipsPerHour = clamped) }
        }
    }

    fun setRetentionPolicy(policy: SleepSoundRetentionPolicy) {
        viewModelScope.launch(ioDispatcher) {
            sleepSoundRepository.updateConfig { it.copy(retentionPolicy = policy) }
            val plan = sleepSoundRepository.runAutoCleanup()
            if (plan.eventsToDelete.isNotEmpty()) {
                refreshFirstPage()
                refreshPendingWakeupPreview()
                refreshTonightCount()
            }
        }
    }

    fun setMaxStorageMb(maxMb: Int) {
        val clamped = maxMb.coerceIn(
            SleepSoundMonitorConfig.MIN_MAX_STORAGE_MB,
            SleepSoundMonitorConfig.MAX_MAX_STORAGE_MB
        )
        viewModelScope.launch(ioDispatcher) {
            sleepSoundRepository.updateConfig { it.copy(maxStorageMb = clamped) }
            val plan = sleepSoundRepository.runAutoCleanup()
            if (plan.eventsToDelete.isNotEmpty()) {
                refreshFirstPage()
                refreshPendingWakeupPreview()
                refreshTonightCount()
            }
        }
    }

    fun setDeleteUnmarkedAfterWake(enabled: Boolean) {
        viewModelScope.launch(ioDispatcher) {
            sleepSoundRepository.updateConfig {
                it.copy(
                    deleteUnmarkedAfterWake = enabled,
                    pendingWakeCleanupNightEndedAtMillis = if (enabled) it.pendingWakeCleanupNightEndedAtMillis else 0L,
                    pendingWakeCleanupDeadlineMillis = if (enabled) it.pendingWakeCleanupDeadlineMillis else 0L
                )
            }
            pendingWakeupReviewEvents.value = if (enabled) {
                sleepSoundRepository.getPendingWakeupReviewEvents(limit = WAKEUP_PREVIEW_LIMIT)
            } else {
                emptyList()
            }
        }
    }

    fun requestNoiseCleanupPreview() {
        isAnalyzingNoiseCleanup.value = true
        viewModelScope.launch(ioDispatcher) {
            try {
                val summary = sleepSoundRepository.analyzeNoiseAndDuplicateCandidates()
                if (summary.totalCount == 0) {
                    noiseCleanupPreview.value = null
                    statusMessage.value = "No se encontraron fragmentos de ruido constante ni duplicados para limpiar."
                } else {
                    noiseCleanupPreview.value = summary
                }
            } finally {
                isAnalyzingNoiseCleanup.value = false
            }
        }
    }

    fun dismissNoiseCleanupPreview() {
        noiseCleanupPreview.value = null
    }

    fun confirmDeleteNoiseAndDuplicates() {
        stopAudioPlayback()
        noiseCleanupPreview.value = null
        viewModelScope.launch(ioDispatcher) {
            val deleted = sleepSoundRepository.deleteNoiseAndDuplicateCandidates()
            refreshFirstPage()
            refreshPendingWakeupPreview()
            refreshTonightCount()
            statusMessage.value = if (deleted > 0) {
                "Se eliminaron $deleted fragmentos de ruido constante o duplicados. Los favoritos se conservaron."
            } else {
                "No había ruido constante ni duplicados por borrar."
            }
        }
    }

    fun deleteAllEvents() {
        stopAudioPlayback()
        viewModelScope.launch(ioDispatcher) {
            val count = sleepSoundRepository.deleteAllEvents()
            pagedEvents.value = emptyList()
            pendingWakeupReviewEvents.value = emptyList()
            hasMoreEvents.value = false
            currentOffset = 0
            eventsTonightCount.value = 0
            statusMessage.value = if (count > 0) {
                "Se eliminaron $count fragmentos de audio."
            } else {
                "No había fragmentos para eliminar."
            }
        }
    }

    fun toggleStarEvent(eventId: String, currentStarred: Boolean) {
        val newStarred = !currentStarred
        pagedEvents.update { list ->
            if (starredOnlyFilter.value && !newStarred) {
                list.filterNot { it.id == eventId }
            } else {
                list.map { if (it.id == eventId) it.copy(starred = newStarred) else it }
            }
        }
        pendingWakeupReviewEvents.update { list ->
            if (newStarred) list.filterNot { it.id == eventId } else list
        }
        viewModelScope.launch(ioDispatcher) {
            sleepSoundRepository.toggleStar(eventId, newStarred)
            if (!newStarred) {
                pendingWakeupReviewEvents.value =
                    sleepSoundRepository.getPendingWakeupReviewEvents(limit = WAKEUP_PREVIEW_LIMIT)
            }
        }
    }

    fun deleteEvent(eventId: String) {
        if (playingEventId.value == eventId) {
            stopAudioPlayback()
        }
        pagedEvents.update { list ->
            val updated = list.filterNot { it.id == eventId }
            if (updated.size != list.size && currentOffset > 0) {
                currentOffset--
            }
            updated
        }
        pendingWakeupReviewEvents.update { list -> list.filterNot { it.id == eventId } }
        viewModelScope.launch(ioDispatcher) {
            sleepSoundRepository.deleteEvent(eventId)
            refreshTonightCount()
        }
    }

    fun selectCategoryFilter(category: SleepSoundCategory?) {
        selectedCategoryFilter.value = if (selectedCategoryFilter.value == category) null else category
    }

    fun toggleStarredFilter() {
        starredOnlyFilter.value = !starredOnlyFilter.value
    }

    fun togglePlayEvent(event: SleepSoundEvent) {
        if (playingEventId.value == event.id) {
            stopAudioPlayback()
            return
        }
        stopAudioPlayback()
        if (event.audioFilePath.isBlank()) {
            statusMessage.value = "El archivo de audio no está disponible."
            return
        }
        val token = playbackToken.incrementAndGet()
        playingEventId.value = event.id
        preparePlaybackJob = viewModelScope.launch {
            val fileExists = withContext(ioDispatcher) {
                runCatching {
                    val f = File(event.audioFilePath)
                    f.exists() && f.isFile
                }.getOrDefault(false)
            }
            if (token != playbackToken.get()) return@launch
            if (!fileExists) {
                playingEventId.value = null
                statusMessage.value = "El archivo de audio no está disponible."
                return@launch
            }
            val player = runCatching {
                MediaPlayer().apply {
                    setDataSource(event.audioFilePath)
                    setOnPreparedListener { prepared ->
                        if (token == playbackToken.get()) {
                            runCatching { prepared.start() }.onFailure {
                                stopAudioPlayback()
                                statusMessage.value = "No se pudo reproducir el fragmento."
                            }
                        } else {
                            runCatching { prepared.release() }
                        }
                    }
                    setOnCompletionListener {
                        if (token == playbackToken.get()) stopAudioPlayback()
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
                playingEventId.value = null
                statusMessage.value = "No se pudo abrir el fragmento de audio."
            }
        }
    }

    private fun stopAudioPlayback() {
        playbackToken.incrementAndGet()
        preparePlaybackJob?.cancel()
        preparePlaybackJob = null
        val old = mediaPlayer
        mediaPlayer = null
        playingEventId.value = null
        if (old != null) {
            runCatching { old.stop() }
            runCatching { old.release() }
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
        const val PAGE_SIZE = SleepSoundRepository.DEFAULT_PAGE_SIZE // 20
        private const val WAKEUP_PREVIEW_LIMIT = 5

        /**
         * Returns the start of the most recent evening window (20:00 local time)
         * so "eventos de la noche" matches overnight captures seamlessly across midnight.
         */
        fun computeStartOfCurrentNightMillis(nowMillis: Long): Long {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                val hour = get(Calendar.HOUR_OF_DAY)
                set(Calendar.HOUR_OF_DAY, 20)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (hour < 20) {
                    add(Calendar.DAY_OF_YEAR, -1)
                }
            }
            return cal.timeInMillis
        }

        fun factory(
            sleepSoundRepository: SleepSoundRepository,
            microphoneCoordinator: MicrophoneCoordinator? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SoundMonitorViewModel(
                    sleepSoundRepository = sleepSoundRepository,
                    microphoneCoordinator = microphoneCoordinator
                ) as T
            }
        }
    }
}
