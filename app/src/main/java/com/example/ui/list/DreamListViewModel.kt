package com.example.ui.list

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.LucidNightRepository
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.SuggestionPreferencesRepository
import com.example.data.repository.DreamRepository
import com.example.domain.model.CustomDreamType
import com.example.domain.model.Dream
import com.example.domain.model.DreamDraft
import com.example.domain.model.DreamEmotion
import com.example.domain.model.DreamType
import com.example.meditation.MeditationService
import com.example.sleep.SleepSoundMonitorService
import com.example.ui.util.DayKey
import com.example.ui.util.dayKeyFromMillis
import com.example.ui.util.endOfDayMillis
import com.example.ui.util.startOfDayMillis
import com.example.data.repository.OfflineFirstDreamRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar

enum class DreamListViewMode {
    LISTA,
    CALENDARIO
}

@Immutable
data class DreamFilterState(
    val searchQuery: String = "",
    val selectedType: DreamType? = null,
    val selectedCustomType: String? = null,
    val selectedTags: Set<String> = emptySet(),
    val selectedEmotions: Set<DreamEmotion> = emptySet(),
    val selectedCustomEmotions: Set<String> = emptySet(),
    val selectedPeople: Set<String> = emptySet(),
    val selectedPlaces: Set<String> = emptySet(),
    val dateFromMillis: Long? = null,
    val dateToMillis: Long? = null
) {
    val activeAdvancedCount: Int
        get() = selectedTags.size +
            selectedEmotions.size +
            selectedCustomEmotions.size +
            selectedPeople.size +
            selectedPlaces.size +
            (if (dateFromMillis != null || dateToMillis != null) 1 else 0)

    val hasAnyFilter: Boolean
        get() = searchQuery.isNotBlank() ||
            selectedType != null ||
            !selectedCustomType.isNullOrBlank() ||
            activeAdvancedCount > 0
}

@Immutable
data class DreamListUiState(
    val allDreamsCount: Int = 0,
    val lucidCount: Int = 0,
    val pendingSyncCount: Int = 0,
    val dreams: List<Dream> = emptyList(),
    val dreamsByDay: Map<DayKey, List<Dream>> = emptyMap(),
    val viewMode: DreamListViewMode = DreamListViewMode.LISTA,
    val selectedYear: Int = Calendar.getInstance().get(Calendar.YEAR),
    val selectedMonth: Int = Calendar.getInstance().get(Calendar.MONTH),
    val selectedDay: DayKey = dayKeyFromMillis(System.currentTimeMillis()),
    val filterState: DreamFilterState = DreamFilterState(),
    val availableCustomTypes: List<CustomDreamType> = emptyList(),
    val availableCustomEmotions: List<String> = emptyList(),
    val availableTags: List<String> = emptyList(),
    val availablePeople: List<String> = emptyList(),
    val availablePlaces: List<String> = emptyList(),
    val hasNewDreamDraft: Boolean = false,
    val showStatsBanner: Boolean = true,
    val activeLucidAlarmMillis: Long? = null,
    val isMeditationRunning: Boolean = false,
    val isSoundMonitorRunning: Boolean = false,
    val isLoading: Boolean = true
) {
    val searchQuery: String get() = filterState.searchQuery
    val selectedType: DreamType? get() = filterState.selectedType
    val selectedCustomType: String? get() = filterState.selectedCustomType
}

class DreamListViewModel(
    private val dreamRepository: DreamRepository,
    settingsRepository: SettingsRepository,
    lucidNightRepository: LucidNightRepository,
    suggestionPreferencesRepository: SuggestionPreferencesRepository? = null
) : ViewModel() {

    private val filterState = MutableStateFlow(DreamFilterState())
    private val viewMode = MutableStateFlow(DreamListViewMode.LISTA)
    private val calendarSelection = MutableStateFlow(
        Triple(
            Calendar.getInstance().get(Calendar.YEAR),
            Calendar.getInstance().get(Calendar.MONTH),
            dayKeyFromMillis(System.currentTimeMillis())
        )
    )

    private val isMeditationRunningFlow = MeditationService.runtimeState
        .map { it.isRunning }
        .distinctUntilChanged()

    private val isSoundMonitorRunningFlow = SleepSoundMonitorService.runtimeState
        .map { it.isServiceRunning }
        .distinctUntilChanged()

    private val savedCustomEmotionsFlow =
        suggestionPreferencesRepository?.customEmotionsFlow ?: flowOf(emptyList())

    private val savedCustomTypesFlow = dreamRepository.observeCustomDreamTypes()

    private val baseDataFlow = combine(
        dreamRepository.observeDreams(includeDeleted = false),
        dreamRepository.observePendingSyncCount(),
        dreamRepository.observeDraft(DreamDraft.KEY_NEW),
        settingsRepository.settingsFlow,
        combine(savedCustomEmotionsFlow, savedCustomTypesFlow) { emotions, types -> emotions to types }
    ) { dreams, pendingCount, newDraft, settings, customPair ->
        val (savedCustomEmotions, savedCustomTypes) = customPair
        val suggestions = OfflineFirstDreamRepository.computeSuggestions(dreams)
        val mergedCustomEmotions = mergeDistinctIgnoringCase(
            savedCustomEmotions + dreams.flatMap { it.customEmotions }
        )
        val mergedCustomTypes = buildList {
            val seen = HashSet<String>()
            savedCustomTypes.forEach { ct ->
                if (seen.add(ct.name.trim().lowercase())) add(ct)
            }
            dreams.forEach { d ->
                val customName = d.customType.trim()
                if (customName.isNotEmpty() && seen.add(customName.lowercase())) {
                    add(CustomDreamType(id = "inferred_${customName.lowercase()}", name = customName))
                }
            }
        }
        BaseData(
            dreams = dreams,
            pendingCount = pendingCount,
            customTypes = mergedCustomTypes,
            customEmotions = mergedCustomEmotions,
            tags = suggestions.tags,
            people = suggestions.people,
            places = suggestions.places,
            hasDraft = newDraft != null && (
                newDraft.titulo.isNotBlank() ||
                    newDraft.relato.isNotBlank() ||
                    newDraft.notas.isNotBlank()
                ),
            showStatsBanner = settings.showStatsBanner
        )
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    val uiState: StateFlow<DreamListUiState> = combine(
        baseDataFlow,
        filterState,
        viewMode,
        calendarSelection,
        combine(
            lucidNightRepository.sessionFlow,
            isMeditationRunningFlow,
            isSoundMonitorRunningFlow
        ) { lucid, medRunning, monitorRunning ->
            Triple(lucid, medRunning, monitorRunning)
        }
    ) { base, filters, mode, calTriple, nightMedMonitor ->
        val (lucidSession, medRunning, monitorRunning) = nightMedMonitor
        val filtered = filterDreams(base.dreams, filters)
        val groupedByDay = filtered.groupBy { dayKeyFromMillis(it.fechaHora) }

        DreamListUiState(
            allDreamsCount = base.dreams.size,
            lucidCount = base.dreams.count { it.customType.isBlank() && it.tipo == DreamType.LUCIDO },
            pendingSyncCount = base.pendingCount,
            dreams = filtered,
            dreamsByDay = groupedByDay,
            viewMode = mode,
            selectedYear = calTriple.first,
            selectedMonth = calTriple.second,
            selectedDay = calTriple.third,
            filterState = filters,
            availableCustomTypes = base.customTypes,
            availableCustomEmotions = base.customEmotions,
            availableTags = base.tags,
            availablePeople = base.people,
            availablePlaces = base.places,
            hasNewDreamDraft = base.hasDraft,
            showStatsBanner = base.showStatsBanner,
            activeLucidAlarmMillis = if (lucidSession.isActive && lucidSession.nextAlarmAtMillis > 0L) {
                lucidSession.nextAlarmAtMillis
            } else {
                null
            },
            isMeditationRunning = medRunning,
            isSoundMonitorRunning = monitorRunning,
            isLoading = false
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DreamListUiState()
        )

    fun setViewMode(mode: DreamListViewMode) {
        viewMode.value = mode
    }

    fun selectCalendarDay(dayKey: DayKey) {
        calendarSelection.value = Triple(dayKey.year, dayKey.month, dayKey)
    }

    fun changeCalendarMonth(deltaMonths: Int) {
        val current = calendarSelection.value
        val cal = Calendar.getInstance().apply {
            clear()
            set(current.first, current.second, 1)
            add(Calendar.MONTH, deltaMonths)
        }
        val newYear = cal.get(Calendar.YEAR)
        val newMonth = cal.get(Calendar.MONTH)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val clampedDay = current.third.day.coerceAtMost(maxDay)
        calendarSelection.value = Triple(newYear, newMonth, DayKey(newYear, newMonth, clampedDay))
    }

    fun onSearchQueryChange(query: String) {
        filterState.update { it.copy(searchQuery = query) }
    }

    fun onTypeFilterSelected(type: DreamType?) {
        filterState.update { state ->
            state.copy(
                selectedType = if (state.selectedType == type) null else type,
                selectedCustomType = null
            )
        }
    }

    fun onCustomTypeFilterSelected(name: String?) {
        val clean = name?.trim()?.takeIf { it.isNotEmpty() }
        filterState.update { state ->
            val toggled = if (clean != null && state.selectedCustomType.equals(clean, ignoreCase = true)) {
                null
            } else {
                clean
            }
            state.copy(selectedType = null, selectedCustomType = toggled)
        }
    }

    fun applyExternalFilter(filter: com.example.domain.model.ExternalDreamListFilter) {
        viewMode.value = DreamListViewMode.LISTA
        filterState.value = DreamFilterState(
            selectedType = if (filter.customType.isNullOrBlank()) filter.type else null,
            selectedCustomType = filter.customType?.trim()?.takeIf { it.isNotEmpty() },
            selectedEmotions = if (filter.emotion != null) setOf(filter.emotion) else emptySet(),
            selectedCustomEmotions = if (!filter.customEmotion.isNullOrBlank()) {
                setOf(filter.customEmotion.trim())
            } else {
                emptySet()
            },
            selectedTags = if (!filter.tag.isNullOrBlank()) setOf(filter.tag.trim()) else emptySet(),
            selectedPeople = if (!filter.person.isNullOrBlank()) setOf(filter.person.trim()) else emptySet(),
            selectedPlaces = if (!filter.place.isNullOrBlank()) setOf(filter.place.trim()) else emptySet(),
            dateFromMillis = filter.dateFromMillis,
            dateToMillis = filter.dateToMillis
        )
    }

    fun toggleTagFilter(tag: String) {
        filterState.update { state ->
            val updated = if (tag in state.selectedTags) state.selectedTags - tag else state.selectedTags + tag
            state.copy(selectedTags = updated)
        }
    }

    fun toggleEmotionFilter(emotion: DreamEmotion) {
        filterState.update { state ->
            val updated = if (emotion in state.selectedEmotions) {
                state.selectedEmotions - emotion
            } else {
                state.selectedEmotions + emotion
            }
            state.copy(selectedEmotions = updated)
        }
    }

    fun toggleCustomEmotionFilter(customEmotion: String) {
        val clean = customEmotion.trim()
        if (clean.isEmpty()) return
        filterState.update { state ->
            val existingMatch = state.selectedCustomEmotions.firstOrNull {
                it.equals(clean, ignoreCase = true)
            }
            val updated = if (existingMatch != null) {
                state.selectedCustomEmotions - existingMatch
            } else {
                state.selectedCustomEmotions + clean
            }
            state.copy(selectedCustomEmotions = updated)
        }
    }

    fun togglePersonFilter(person: String) {
        filterState.update { state ->
            val updated = if (person in state.selectedPeople) {
                state.selectedPeople - person
            } else {
                state.selectedPeople + person
            }
            state.copy(selectedPeople = updated)
        }
    }

    fun togglePlaceFilter(place: String) {
        filterState.update { state ->
            val updated = if (place in state.selectedPlaces) {
                state.selectedPlaces - place
            } else {
                state.selectedPlaces + place
            }
            state.copy(selectedPlaces = updated)
        }
    }

    fun setDateRange(fromMillis: Long?, toMillis: Long?) {
        val normalizedFrom = fromMillis?.let { startOfDayMillis(it) }
        val normalizedTo = toMillis?.let { endOfDayMillis(it) }
        if (normalizedFrom != null && normalizedTo != null && normalizedFrom > normalizedTo) {
            filterState.update {
                it.copy(
                    dateFromMillis = startOfDayMillis(normalizedTo),
                    dateToMillis = endOfDayMillis(normalizedFrom)
                )
            }
        } else {
            filterState.update {
                it.copy(dateFromMillis = normalizedFrom, dateToMillis = normalizedTo)
            }
        }
    }

    fun clearFilters() {
        filterState.value = DreamFilterState()
    }

    fun restoreDream(id: String) {
        viewModelScope.launch {
            dreamRepository.restoreDream(id)
        }
    }

    private data class BaseData(
        val dreams: List<Dream>,
        val pendingCount: Int,
        val customTypes: List<CustomDreamType>,
        val customEmotions: List<String>,
        val tags: List<String>,
        val people: List<String>,
        val places: List<String>,
        val hasDraft: Boolean,
        val showStatsBanner: Boolean
    )

    companion object {
        private fun mergeDistinctIgnoringCase(items: List<String>): List<String> {
            val seen = HashSet<String>()
            val result = ArrayList<String>()
            items.forEach { raw ->
                val clean = raw.trim()
                if (clean.isNotEmpty() && seen.add(clean.lowercase())) {
                    result.add(clean)
                }
            }
            return result
        }

        fun filterDreams(dreams: List<Dream>, filters: DreamFilterState): List<Dream> {
            val q = filters.searchQuery.trim()
            val from = filters.dateFromMillis?.let { startOfDayMillis(it) }
            val to = filters.dateToMillis?.let { endOfDayMillis(it) }

            return dreams.filter { dream ->
                val matchesType = when {
                    !filters.selectedCustomType.isNullOrBlank() ->
                        dream.customType.equals(filters.selectedCustomType, ignoreCase = true)
                    filters.selectedType != null ->
                        dream.customType.isBlank() && dream.tipo == filters.selectedType
                    else -> true
                }
                val matchesQuery = if (q.isEmpty()) {
                    true
                } else {
                    dream.titulo.contains(q, ignoreCase = true) ||
                        dream.relato.contains(q, ignoreCase = true) ||
                        dream.notas.contains(q, ignoreCase = true) ||
                        dream.effectiveTypeLabel().contains(q, ignoreCase = true) ||
                        dream.etiquetas.any { it.contains(q, ignoreCase = true) } ||
                        dream.personas.any { it.contains(q, ignoreCase = true) } ||
                        dream.lugares.any { it.contains(q, ignoreCase = true) } ||
                        dream.emociones.any { it.labelEs.contains(q, ignoreCase = true) } ||
                        dream.customEmotions.any { it.contains(q, ignoreCase = true) }
                }
                val matchesTags = filters.selectedTags.all { selected ->
                    dream.etiquetas.any { it.equals(selected, ignoreCase = true) }
                }
                val matchesEmotions = filters.selectedEmotions.all { it in dream.emociones }
                val matchesCustomEmotions = filters.selectedCustomEmotions.all { selected ->
                    dream.customEmotions.any { it.equals(selected, ignoreCase = true) }
                }
                val matchesPeople = filters.selectedPeople.all { selected ->
                    dream.personas.any { it.equals(selected, ignoreCase = true) }
                }
                val matchesPlaces = filters.selectedPlaces.all { selected ->
                    dream.lugares.any { it.equals(selected, ignoreCase = true) }
                }
                val matchesFrom = from == null || dream.fechaHora >= from
                val matchesTo = to == null || dream.fechaHora <= to

                matchesType &&
                    matchesQuery &&
                    matchesTags &&
                    matchesEmotions &&
                    matchesCustomEmotions &&
                    matchesPeople &&
                    matchesPlaces &&
                    matchesFrom &&
                    matchesTo
            }
        }

        fun factory(
            dreamRepository: DreamRepository,
            settingsRepository: SettingsRepository,
            lucidNightRepository: LucidNightRepository,
            suggestionPreferencesRepository: SuggestionPreferencesRepository? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DreamListViewModel(
                    dreamRepository = dreamRepository,
                    settingsRepository = settingsRepository,
                    lucidNightRepository = lucidNightRepository,
                    suggestionPreferencesRepository = suggestionPreferencesRepository
                ) as T
            }
        }
    }
}
