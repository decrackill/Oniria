package com.example.ui.statistics

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.LucidNightRepository
import com.example.data.preferences.RealityCheckRepository
import com.example.data.preferences.SleepSoundRepository
import com.example.data.repository.DreamRepository
import com.example.data.repository.MeditationRepository
import com.example.domain.model.CustomDreamType
import com.example.domain.model.Dream
import com.example.domain.model.DreamStatisticsCalculator
import com.example.domain.model.DreamStatisticsExtendedCalculator
import com.example.domain.model.DreamStatisticsExtendedReport
import com.example.domain.model.DreamStatisticsReport
import com.example.domain.model.EmotionRangePreset
import com.example.domain.model.LucidMorningRecord
import com.example.domain.model.LucidNightConfig
import com.example.domain.model.MeditationSessionRecord
import com.example.domain.model.QualityClarityMetric
import com.example.domain.model.RadarComparisonMode
import com.example.domain.model.RealityCheckLog
import com.example.domain.model.SleepSoundEvent
import com.example.domain.model.StatisticsSection
import com.example.domain.model.StatsDatePreset
import com.example.domain.model.StatsSeriesOption
import com.example.domain.model.StatsSymbolFilter
import com.example.domain.model.SymbolStatItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.util.Calendar
import java.util.concurrent.atomic.AtomicInteger

@Immutable
data class DreamStatisticsUiState(
    val isLoading: Boolean = true,
    val selectedSection: StatisticsSection = StatisticsSection.RESUMEN,
    val selectedPreset: StatsDatePreset = StatsDatePreset.ALL,
    val dateFromMillis: Long? = null,
    val dateToMillis: Long? = null,
    val emotionRange: EmotionRangePreset = EmotionRangePreset.ALL,
    val symbolFilter: StatsSymbolFilter = StatsSymbolFilter.ALL,
    val selectedSeriesKeys: Set<String> = setOf(StatsSeriesOption.KEY_TOTAL),
    val qualityClarityMetric: QualityClarityMetric = QualityClarityMetric.AMBAS,
    val radarMode: RadarComparisonMode = RadarComparisonMode.EMOCIONES,
    val report: DreamStatisticsReport = DreamStatisticsReport(),
    val extended: DreamStatisticsExtendedReport = DreamStatisticsExtendedReport()
) {
    val hasDateFilter: Boolean
        get() = dateFromMillis != null || dateToMillis != null

    val visibleSymbols: List<SymbolStatItem>
        get() = when (symbolFilter) {
            StatsSymbolFilter.ALL -> report.topSymbols
            StatsSymbolFilter.TAGS -> report.topTags
            StatsSymbolFilter.PEOPLE -> report.topPeople
            StatsSymbolFilter.PLACES -> report.topPlaces
        }
}

private data class StatisticsDataFilterState(
    val selectedPreset: StatsDatePreset = StatsDatePreset.ALL,
    val dateFromMillis: Long? = null,
    val dateToMillis: Long? = null,
    val emotionRange: EmotionRangePreset = EmotionRangePreset.ALL
)

private data class StatisticsDisplayState(
    val selectedSection: StatisticsSection = StatisticsSection.RESUMEN,
    val symbolFilter: StatsSymbolFilter = StatsSymbolFilter.ALL,
    val selectedSeriesKeys: Set<String> = setOf(StatsSeriesOption.KEY_TOTAL),
    val qualityClarityMetric: QualityClarityMetric = QualityClarityMetric.AMBAS,
    val radarMode: RadarComparisonMode = RadarComparisonMode.EMOCIONES
)

private data class StatisticsCacheKey(
    val dreams: List<Dream>,
    val supplementary: SupplementaryStatsData,
    val dateFromMillis: Long?,
    val dateToMillis: Long?,
    val emotionRange: EmotionRangePreset
)

private data class ComputedStatsResult(
    val dataFilters: StatisticsDataFilterState,
    val extended: DreamStatisticsExtendedReport,
    val validSeriesKeys: Set<String>
)

private data class SupplementaryStatsData(
    val rcLogs: List<RealityCheckLog> = emptyList(),
    val meditationSessions: List<MeditationSessionRecord> = emptyList(),
    val morningRecords: List<LucidMorningRecord> = emptyList(),
    val lucidConfig: LucidNightConfig = LucidNightConfig(),
    val soundEvents: List<SleepSoundEvent> = emptyList(),
    val customDreamTypes: List<CustomDreamType> = emptyList()
)

class DreamStatisticsViewModel(
    dreamRepository: DreamRepository,
    realityCheckRepository: RealityCheckRepository? = null,
    meditationRepository: MeditationRepository? = null,
    lucidNightRepository: LucidNightRepository? = null,
    sleepSoundRepository: SleepSoundRepository? = null,
    computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val dataFilterState = MutableStateFlow(StatisticsDataFilterState())
    private val displayState = MutableStateFlow(StatisticsDisplayState())

    private val cacheLock = Any()
    private val reportCache = object : LinkedHashMap<StatisticsCacheKey, DreamStatisticsExtendedReport>(
        MAX_CACHE_ENTRIES + 1,
        0.75f,
        true
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<StatisticsCacheKey, DreamStatisticsExtendedReport>?
        ): Boolean = size > MAX_CACHE_ENTRIES
    }

    internal val calculationCount = AtomicInteger(0)

    private val supplementaryFlow = combine(
        combine(
            realityCheckRepository?.completedLogsFlow ?: flowOf(emptyList()),
            meditationRepository?.sessionsFlow ?: flowOf(emptyList()),
            realityCheckRepository?.morningRecordsFlow ?: flowOf(emptyList())
        ) { rcLogs, medSessions, morningRecords ->
            Triple(rcLogs, medSessions, morningRecords)
        },
        combine(
            lucidNightRepository?.configFlow ?: flowOf(LucidNightConfig()),
            sleepSoundRepository?.eventsFlow ?: flowOf(emptyList()),
            dreamRepository.observeCustomDreamTypes()
        ) { lucidConfig, soundEvents, customTypes ->
            Triple(lucidConfig, soundEvents, customTypes)
        }
    ) { firstTriple, secondTriple ->
        SupplementaryStatsData(
            rcLogs = firstTriple.first,
            meditationSessions = firstTriple.second,
            morningRecords = firstTriple.third,
            lucidConfig = secondTriple.first,
            soundEvents = secondTriple.second,
            customDreamTypes = secondTriple.third
        )
    }.distinctUntilChanged()

    private val computedReportFlow = combine(
        dreamRepository.observeDreams(includeDeleted = false).distinctUntilChanged(),
        supplementaryFlow,
        dataFilterState
    ) { dreams, supplementary, dataFilters ->
        val cacheKey = StatisticsCacheKey(
            dreams = dreams,
            supplementary = supplementary,
            dateFromMillis = dataFilters.dateFromMillis,
            dateToMillis = dataFilters.dateToMillis,
            emotionRange = dataFilters.emotionRange
        )
        val cached = synchronized(cacheLock) { reportCache[cacheKey] }
        val extended = cached ?: DreamStatisticsExtendedCalculator.calculate(
            dreams = dreams,
            dateFromMillis = dataFilters.dateFromMillis,
            dateToMillis = dataFilters.dateToMillis,
            emotionRange = dataFilters.emotionRange,
            realityCheckLogs = supplementary.rcLogs,
            meditationSessions = supplementary.meditationSessions,
            lucidMorningRecords = supplementary.morningRecords,
            lucidNightConfig = supplementary.lucidConfig,
            sleepSoundEvents = supplementary.soundEvents,
            customDreamTypes = supplementary.customDreamTypes
        ).also { computed ->
            calculationCount.incrementAndGet()
            synchronized(cacheLock) { reportCache[cacheKey] = computed }
        }
        val validKeys = extended.availableSeries.mapTo(HashSet()) { it.key }
        ComputedStatsResult(
            dataFilters = dataFilters,
            extended = extended,
            validSeriesKeys = validKeys
        )
    }.flowOn(computeDispatcher)

    val uiState: StateFlow<DreamStatisticsUiState> = combine(
        computedReportFlow,
        displayState
    ) { computed, display ->
        val effectiveSelectedSeries = display.selectedSeriesKeys
            .filter { it in computed.validSeriesKeys }
            .toSet()
            .ifEmpty { setOf(StatsSeriesOption.KEY_TOTAL) }

        DreamStatisticsUiState(
            isLoading = false,
            selectedSection = display.selectedSection,
            selectedPreset = computed.dataFilters.selectedPreset,
            dateFromMillis = computed.dataFilters.dateFromMillis,
            dateToMillis = computed.dataFilters.dateToMillis,
            emotionRange = computed.dataFilters.emotionRange,
            symbolFilter = display.symbolFilter,
            selectedSeriesKeys = effectiveSelectedSeries,
            qualityClarityMetric = display.qualityClarityMetric,
            radarMode = display.radarMode,
            report = computed.extended.base,
            extended = computed.extended
        )
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DreamStatisticsUiState()
        )

    fun selectSection(section: StatisticsSection) {
        displayState.update { it.copy(selectedSection = section) }
    }

    fun selectEmotionRange(range: EmotionRangePreset) {
        dataFilterState.update { it.copy(emotionRange = range) }
    }

    fun toggleSeriesKey(key: String) {
        displayState.update { current ->
            val updated = if (key in current.selectedSeriesKeys) {
                val without = current.selectedSeriesKeys - key
                if (without.isEmpty()) setOf(StatsSeriesOption.KEY_TOTAL) else without
            } else {
                current.selectedSeriesKeys + key
            }
            current.copy(selectedSeriesKeys = updated)
        }
    }

    fun selectQualityClarityMetric(metric: QualityClarityMetric) {
        displayState.update { it.copy(qualityClarityMetric = metric) }
    }

    fun selectRadarMode(mode: RadarComparisonMode) {
        displayState.update { it.copy(radarMode = mode) }
    }

    fun selectPreset(preset: StatsDatePreset, nowMillis: Long = System.currentTimeMillis()) {
        when (preset) {
            StatsDatePreset.ALL -> clearDateFilter()
            StatsDatePreset.LAST_7_DAYS -> {
                val from = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    add(Calendar.DAY_OF_YEAR, -6)
                }.timeInMillis
                dataFilterState.update {
                    it.copy(
                        selectedPreset = StatsDatePreset.LAST_7_DAYS,
                        dateFromMillis = from,
                        dateToMillis = nowMillis
                    )
                }
            }
            StatsDatePreset.LAST_30_DAYS -> {
                val from = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    add(Calendar.DAY_OF_YEAR, -29)
                }.timeInMillis
                dataFilterState.update {
                    it.copy(
                        selectedPreset = StatsDatePreset.LAST_30_DAYS,
                        dateFromMillis = from,
                        dateToMillis = nowMillis
                    )
                }
            }
            StatsDatePreset.LAST_90_DAYS -> {
                val from = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    add(Calendar.DAY_OF_YEAR, -89)
                }.timeInMillis
                dataFilterState.update {
                    it.copy(
                        selectedPreset = StatsDatePreset.LAST_90_DAYS,
                        dateFromMillis = from,
                        dateToMillis = nowMillis
                    )
                }
            }
            StatsDatePreset.THIS_YEAR -> {
                val from = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    set(Calendar.MONTH, Calendar.JANUARY)
                    set(Calendar.DAY_OF_MONTH, 1)
                }.timeInMillis
                dataFilterState.update {
                    it.copy(
                        selectedPreset = StatsDatePreset.THIS_YEAR,
                        dateFromMillis = from,
                        dateToMillis = nowMillis
                    )
                }
            }
            StatsDatePreset.CUSTOM -> {
                dataFilterState.update { it.copy(selectedPreset = StatsDatePreset.CUSTOM) }
            }
        }
    }

    fun setDateFrom(millis: Long?) {
        dataFilterState.update { current ->
            val (normalizedFrom, normalizedTo) = DreamStatisticsCalculator.normalizeRange(
                millis,
                current.dateToMillis
            )
            current.copy(
                selectedPreset = if (normalizedFrom == null && normalizedTo == null) {
                    StatsDatePreset.ALL
                } else {
                    StatsDatePreset.CUSTOM
                },
                dateFromMillis = normalizedFrom,
                dateToMillis = normalizedTo
            )
        }
    }

    fun setDateTo(millis: Long?) {
        dataFilterState.update { current ->
            val (normalizedFrom, normalizedTo) = DreamStatisticsCalculator.normalizeRange(
                current.dateFromMillis,
                millis
            )
            current.copy(
                selectedPreset = if (normalizedFrom == null && normalizedTo == null) {
                    StatsDatePreset.ALL
                } else {
                    StatsDatePreset.CUSTOM
                },
                dateFromMillis = normalizedFrom,
                dateToMillis = normalizedTo
            )
        }
    }

    fun setDateRange(fromMillis: Long?, toMillis: Long?) {
        val (normalizedFrom, normalizedTo) = DreamStatisticsCalculator.normalizeRange(fromMillis, toMillis)
        dataFilterState.update {
            it.copy(
                selectedPreset = if (normalizedFrom == null && normalizedTo == null) {
                    StatsDatePreset.ALL
                } else {
                    StatsDatePreset.CUSTOM
                },
                dateFromMillis = normalizedFrom,
                dateToMillis = normalizedTo
            )
        }
    }

    fun clearDateFilter() {
        dataFilterState.update {
            it.copy(
                selectedPreset = StatsDatePreset.ALL,
                dateFromMillis = null,
                dateToMillis = null
            )
        }
    }

    fun selectSymbolFilter(filter: StatsSymbolFilter) {
        displayState.update { it.copy(symbolFilter = filter) }
    }

    companion object {
        private const val MAX_CACHE_ENTRIES = 6

        fun factory(
            dreamRepository: DreamRepository,
            realityCheckRepository: RealityCheckRepository? = null,
            meditationRepository: MeditationRepository? = null,
            lucidNightRepository: LucidNightRepository? = null,
            sleepSoundRepository: SleepSoundRepository? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DreamStatisticsViewModel(
                    dreamRepository = dreamRepository,
                    realityCheckRepository = realityCheckRepository,
                    meditationRepository = meditationRepository,
                    lucidNightRepository = lucidNightRepository,
                    sleepSoundRepository = sleepSoundRepository
                ) as T
            }
        }
    }
}
