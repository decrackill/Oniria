package com.example.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.RealityCheckRepository
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.SuggestionPreferencesRepository
import com.example.data.repository.DreamRepository
import com.example.domain.model.CustomDreamType
import com.example.domain.model.Dream
import com.example.domain.model.DreamAlias
import com.example.domain.model.DreamDraft
import com.example.domain.model.DreamEmotion
import com.example.domain.model.DreamNarrativeSuggester
import com.example.domain.model.DreamSuggestions
import com.example.domain.model.DreamType
import com.example.domain.model.NarrativeSuggestion
import com.example.domain.model.PracticedRealityChallengeSuggestion
import com.example.domain.model.RealityCheckLog
import com.example.domain.model.RealityCheckPlanner
import com.example.domain.model.SuggestionFeedback
import com.example.domain.model.SuggestionSource
import com.example.domain.model.SuggestionTargetCategory
import com.example.domain.model.SyncStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class DraftStatus {
    NONE,
    SAVING,
    SAVED
}

data class DreamEditorUiState(
    val id: String = UUID.randomUUID().toString(),
    val isEditing: Boolean = false,
    val isLoading: Boolean = true,
    val titulo: String = "",
    val relato: String = "",
    val fechaHora: Long = System.currentTimeMillis(),
    val tipo: DreamType = DreamType.NORMAL,
    val customType: String = "",
    val savedCustomTypes: List<CustomDreamType> = emptyList(),
    val emociones: List<DreamEmotion> = emptyList(),
    val customEmotions: List<String> = emptyList(),
    val savedCustomEmotions: List<String> = emptyList(),
    val intensidad: Int = 3,
    val claridad: Int = 3,
    val calidadSueno: Int = 3,
    val etiquetas: List<String> = emptyList(),
    val personas: List<String> = emptyList(),
    val lugares: List<String> = emptyList(),
    val notas: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
    val validationError: String? = null,
    val isSaving: Boolean = false,
    val draftStatus: DraftStatus = DraftStatus.NONE,
    val draftRecovered: Boolean = false,
    val tagSuggestions: List<String> = DEFAULT_TAGS,
    val peopleSuggestions: List<String> = DEFAULT_PEOPLE,
    val placeSuggestions: List<String> = DEFAULT_PLACES,
    val narrativeSuggestions: List<NarrativeSuggestion> = emptyList(),
    val emotionSuggestions: List<NarrativeSuggestion> = emptyList(),
    val suggestedDreamType: NarrativeSuggestion? = null,
    val practicedRealitySuggestion: PracticedRealityChallengeSuggestion? = null
) {
    companion object {
        val DEFAULT_TAGS = listOf("volar", "agua", "casa", "viaje", "oscuridad", "luces")
        val DEFAULT_PEOPLE = listOf("Familia", "Amistad", "Desconocido", "Yo")
        val DEFAULT_PLACES = listOf("Casa", "Bosque", "Ciudad", "Mar", "Escuela")
    }
}

@OptIn(FlowPreview::class)
class DreamEditorViewModel(
    private val dreamId: String?,
    private val dreamRepository: DreamRepository,
    private val settingsRepository: SettingsRepository,
    private val realityCheckRepository: RealityCheckRepository? = null,
    private val suggestionPreferencesRepository: SuggestionPreferencesRepository? = null
) : ViewModel() {

    private val draftKey: String = if (dreamId == null) {
        DreamDraft.KEY_NEW
    } else {
        DreamDraft.keyForEdit(dreamId)
    }

    private val _uiState = MutableStateFlow(DreamEditorUiState(isEditing = dreamId != null))
    val uiState: StateFlow<DreamEditorUiState> = _uiState.asStateFlow()

    private val analyzedRelato = MutableStateFlow("")
    private var dismissedSuggestionIds: Set<String> = emptySet()
    private var cachedUsedSuggestions: DreamSuggestions = DreamSuggestions()
    private var cachedAliases: List<DreamAlias> = SuggestionPreferencesRepository.defaultAliases()
    private var cachedSavedCustomEmotions: List<String> = emptyList()
    private var cachedFeedbackMap: Map<String, SuggestionFeedback> = emptyMap()

    private var cachedRealityLogs: List<RealityCheckLog> = emptyList()
    private var hasUserEdited = false
    private var isSavedToDreams = false

    init {
        viewModelScope.launch {
            loadInitialState()
        }

        viewModelScope.launch {
            dreamRepository.observeUsedSuggestions().collectLatest { used ->
                cachedUsedSuggestions = used
                _uiState.update { state ->
                    state.copy(
                        tagSuggestions = mergeSuggestions(used.tags, DreamEditorUiState.DEFAULT_TAGS),
                        peopleSuggestions = mergeSuggestions(used.people, DreamEditorUiState.DEFAULT_PEOPLE),
                        placeSuggestions = mergeSuggestions(used.places, DreamEditorUiState.DEFAULT_PLACES)
                    )
                }
                refreshNarrativeSuggestions()
            }
        }

        viewModelScope.launch {
            dreamRepository.observeCustomDreamTypes().collectLatest { types ->
                _uiState.update { it.copy(savedCustomTypes = types) }
            }
        }

        if (suggestionPreferencesRepository != null) {
            viewModelScope.launch {
                suggestionPreferencesRepository.aliasesFlow.collectLatest { aliases ->
                    cachedAliases = aliases
                    refreshNarrativeSuggestions()
                }
            }
            viewModelScope.launch {
                suggestionPreferencesRepository.customEmotionsFlow.collectLatest { saved ->
                    cachedSavedCustomEmotions = saved
                    _uiState.update { state ->
                        val merged = mergeSuggestions(saved, state.savedCustomEmotions)
                        state.copy(savedCustomEmotions = merged)
                    }
                    refreshNarrativeSuggestions()
                }
            }
            viewModelScope.launch {
                suggestionPreferencesRepository.feedbackFlow.collectLatest { feedback ->
                    cachedFeedbackMap = feedback
                    refreshNarrativeSuggestions()
                }
            }
        }

        if (realityCheckRepository != null) {
            viewModelScope.launch {
                realityCheckRepository.completedLogsFlow.collectLatest { logs ->
                    cachedRealityLogs = logs
                    refreshRealitySuggestion()
                }
            }
        }

        viewModelScope.launch {
            _uiState
                .map { it.relato }
                .distinctUntilChanged()
                .debounce(600)
                .collectLatest { text ->
                    analyzedRelato.value = text
                }
        }

        viewModelScope.launch {
            analyzedRelato.collectLatest {
                refreshNarrativeSuggestions()
            }
        }

        viewModelScope.launch {
            _uiState
                .map { it.toDraftSnapshot() }
                .distinctUntilChanged()
                .debounce(450)
                .collectLatest {
                    val current = _uiState.value
                    if (!current.isLoading && hasUserEdited && !isSavedToDreams) {
                        persistDraft(current)
                    }
                }
        }
    }

    private suspend fun loadInitialState() {
        val draft = dreamRepository.getDraft(draftKey)
        if (dreamId != null) {
            val existing = dreamRepository.getDreamById(dreamId)
            if (existing != null) {
                val useDraft = draft != null && draft.updatedAt > existing.updatedAt && hasMeaningfulContent(draft)
                if (useDraft && draft != null) {
                    _uiState.update { state ->
                        state.copy(
                            id = existing.id,
                            isEditing = true,
                            isLoading = false,
                            titulo = draft.titulo,
                            relato = draft.relato,
                            fechaHora = draft.fechaHora,
                            tipo = draft.tipo,
                            customType = draft.customType,
                            emociones = draft.emociones,
                            customEmotions = draft.customEmotions,
                            intensidad = draft.intensidad,
                            claridad = draft.claridad,
                            calidadSueno = draft.calidadSueno,
                            etiquetas = draft.etiquetas,
                            personas = draft.personas,
                            lugares = draft.lugares,
                            notas = draft.notas,
                            createdAt = existing.createdAt,
                            deleted = existing.deleted,
                            draftStatus = DraftStatus.SAVED,
                            draftRecovered = true
                        )
                    }
                    analyzedRelato.value = draft.relato
                } else {
                    _uiState.update { state ->
                        state.copy(
                            id = existing.id,
                            isEditing = true,
                            isLoading = false,
                            titulo = existing.titulo,
                            relato = existing.relato,
                            fechaHora = existing.fechaHora,
                            tipo = existing.tipo,
                            customType = existing.customType,
                            emociones = existing.emociones,
                            customEmotions = existing.customEmotions,
                            intensidad = existing.intensidad,
                            claridad = existing.claridad,
                            calidadSueno = existing.calidadSueno,
                            etiquetas = existing.etiquetas,
                            personas = existing.personas,
                            lugares = existing.lugares,
                            notas = existing.notas,
                            createdAt = existing.createdAt,
                            deleted = existing.deleted,
                            draftStatus = DraftStatus.NONE,
                            draftRecovered = false
                        )
                    }
                    analyzedRelato.value = existing.relato
                }
                refreshRealitySuggestion()
                refreshNarrativeSuggestions()
                return
            }
        }

        val settings = settingsRepository.settingsFlow.first()
        if (draft != null && hasMeaningfulContent(draft)) {
            _uiState.update { state ->
                state.copy(
                    id = draft.dreamId,
                    isEditing = false,
                    isLoading = false,
                    titulo = draft.titulo,
                    relato = draft.relato,
                    fechaHora = draft.fechaHora,
                    tipo = if (hasUserEdited) state.tipo else draft.tipo,
                    customType = if (hasUserEdited) state.customType else draft.customType,
                    emociones = draft.emociones,
                    customEmotions = draft.customEmotions,
                    intensidad = draft.intensidad,
                    claridad = draft.claridad,
                    calidadSueno = draft.calidadSueno,
                    etiquetas = draft.etiquetas,
                    personas = draft.personas,
                    lugares = draft.lugares,
                    notas = draft.notas,
                    draftStatus = DraftStatus.SAVED,
                    draftRecovered = true
                )
            }
            analyzedRelato.value = draft.relato
        } else {
            _uiState.update { state ->
                state.copy(
                    isEditing = false,
                    isLoading = false,
                    tipo = if (hasUserEdited) state.tipo else settings.defaultDreamType,
                    draftStatus = DraftStatus.NONE,
                    draftRecovered = false
                )
            }
        }
        refreshRealitySuggestion()
        refreshNarrativeSuggestions()
    }

    private fun markEdited(transform: (DreamEditorUiState) -> DreamEditorUiState) {
        hasUserEdited = true
        _uiState.update { state ->
            transform(state).copy(draftStatus = DraftStatus.SAVING)
        }
    }

    fun onTituloChange(value: String) {
        markEdited { it.copy(titulo = value, validationError = null) }
    }

    fun onRelatoChange(value: String) {
        markEdited { it.copy(relato = value, validationError = null) }
    }

    fun onRelatoDictationFinished(fullText: String) {
        markEdited { it.copy(relato = fullText, validationError = null) }
        analyzedRelato.value = fullText
        refreshNarrativeSuggestions()
    }

    fun onFechaHoraChange(value: Long) {
        markEdited { it.copy(fechaHora = value) }
        refreshRealitySuggestion()
    }

    fun onTipoChange(value: DreamType) {
        markEdited { it.copy(tipo = value, customType = "") }
        refreshRealitySuggestion()
        refreshNarrativeSuggestions()
    }

    fun onCustomTypeSelected(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        markEdited { it.copy(tipo = DreamType.NORMAL, customType = clean) }
        refreshRealitySuggestion()
        refreshNarrativeSuggestions()
    }

    fun createAndSelectCustomDreamType(name: String, colorHex: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val newType = CustomDreamType(
            name = clean,
            colorHex = colorHex.trim().ifBlank { CustomDreamType.DEFAULT_COLOR_HEX }
        )
        markEdited { state ->
            val exists = state.savedCustomTypes.any { it.name.equals(clean, ignoreCase = true) }
            val updatedList = if (exists) {
                state.savedCustomTypes.map {
                    if (it.name.equals(clean, ignoreCase = true)) {
                        it.copy(name = clean, colorHex = newType.colorHex)
                    } else it
                }
            } else {
                state.savedCustomTypes + newType
            }
            state.copy(
                tipo = DreamType.NORMAL,
                customType = clean,
                savedCustomTypes = updatedList
            )
        }
        viewModelScope.launch {
            dreamRepository.saveCustomDreamType(newType)
        }
        refreshRealitySuggestion()
        refreshNarrativeSuggestions()
    }

    fun applyPracticedRealitySuggestion() {
        val suggestion = _uiState.value.practicedRealitySuggestion ?: return
        val line = "Prueba de realidad practicada: ${suggestion.challengeText}"
        markEdited { state ->
            val currentNotes = state.notas.trim()
            val updatedNotes = when {
                currentNotes.contains(suggestion.challengeText, ignoreCase = true) -> state.notas
                currentNotes.isEmpty() -> line
                else -> "$currentNotes\n$line"
            }
            state.copy(notas = updatedNotes)
        }
    }

    private fun refreshRealitySuggestion() {
        val current = _uiState.value
        val suggestion = if (current.tipo == DreamType.LUCIDO) {
            RealityCheckPlanner.suggestPracticedChallengeForDream(
                logs = cachedRealityLogs,
                referenceMillis = current.fechaHora
            )
        } else {
            null
        }
        _uiState.update { it.copy(practicedRealitySuggestion = suggestion) }
    }

    fun toggleEmotion(emotion: DreamEmotion) {
        markEdited { state ->
            val updated = if (emotion in state.emociones) {
                state.emociones - emotion
            } else {
                state.emociones + emotion
            }
            state.copy(emociones = updated)
        }
        refreshNarrativeSuggestions()
    }

    fun toggleCustomEmotion(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        markEdited { state ->
            val exists = state.customEmotions.any { it.equals(clean, ignoreCase = true) }
            val updated = if (exists) {
                state.customEmotions.filterNot { it.equals(clean, ignoreCase = true) }
            } else {
                state.customEmotions + clean
            }
            state.copy(customEmotions = updated)
        }
        refreshNarrativeSuggestions()
    }

    fun addAndSelectCustomEmotion(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        markEdited { state ->
            val updatedSelected = if (state.customEmotions.any { it.equals(clean, ignoreCase = true) }) {
                state.customEmotions
            } else {
                state.customEmotions + clean
            }
            val updatedSaved = if (state.savedCustomEmotions.any { it.equals(clean, ignoreCase = true) }) {
                state.savedCustomEmotions
            } else {
                listOf(clean) + state.savedCustomEmotions
            }
            state.copy(
                customEmotions = updatedSelected,
                savedCustomEmotions = updatedSaved
            )
        }
        if (suggestionPreferencesRepository != null) {
            viewModelScope.launch {
                suggestionPreferencesRepository.addCustomEmotion(clean)
            }
        }
        refreshNarrativeSuggestions()
    }

    fun acceptNarrativeSuggestion(
        suggestion: NarrativeSuggestion,
        confirmedCategory: SuggestionTargetCategory? = null
    ) {
        val category = confirmedCategory ?: suggestion.category
        when (category) {
            SuggestionTargetCategory.TAG -> addEtiqueta(suggestion.label)
            SuggestionTargetCategory.PERSON -> addPersona(suggestion.label)
            SuggestionTargetCategory.PLACE -> addLugar(suggestion.label)
            SuggestionTargetCategory.CUSTOM_EMOTION -> {
                markEdited { state ->
                    if (state.customEmotions.any { it.equals(suggestion.label, ignoreCase = true) }) {
                        state
                    } else {
                        state.copy(customEmotions = state.customEmotions + suggestion.label)
                    }
                }
            }
            SuggestionTargetCategory.EMOTION -> {
                suggestion.emotion?.let { emotion ->
                    markEdited { state ->
                        if (emotion in state.emociones) state
                        else state.copy(emociones = state.emociones + emotion)
                    }
                }
            }
            SuggestionTargetCategory.DREAM_TYPE -> {
                suggestion.dreamType?.let { type ->
                    onTipoChange(type)
                }
            }
        }
        if (suggestionPreferencesRepository != null) {
            val isEntity = suggestion.source == SuggestionSource.CAPITALIZED_ENTITY ||
                suggestion.requiresConfirmation
            viewModelScope.launch {
                suggestionPreferencesRepository.recordAccepted(
                    feedbackKey = suggestion.feedbackKey,
                    displayLabel = suggestion.label,
                    confirmedCategory = category,
                    alsoRecordEntityKey = isEntity
                )
            }
        }
        refreshNarrativeSuggestions()
    }

    fun dismissNarrativeSuggestion(suggestion: NarrativeSuggestion) {
        val normLabel = DreamNarrativeSuggester.normalizeForMatch(suggestion.label)
        val extraEntityId = "chip:ENTITY:$normLabel"
        dismissedSuggestionIds = dismissedSuggestionIds + suggestion.id + extraEntityId
        if (suggestionPreferencesRepository != null) {
            viewModelScope.launch {
                suggestionPreferencesRepository.recordDismissed(
                    feedbackKey = suggestion.feedbackKey,
                    displayLabel = suggestion.label,
                    category = suggestion.category
                )
            }
        }
        refreshNarrativeSuggestions()
    }

    private fun refreshNarrativeSuggestions() {
        val text = analyzedRelato.value
        val state = _uiState.value
        val result = DreamNarrativeSuggester.analyze(
            relato = text,
            usedSuggestions = cachedUsedSuggestions,
            savedCustomEmotions = mergeSuggestions(cachedSavedCustomEmotions, state.savedCustomEmotions),
            aliases = cachedAliases,
            feedbackMap = cachedFeedbackMap,
            currentTags = state.etiquetas,
            currentPeople = state.personas,
            currentPlaces = state.lugares,
            currentEmotions = state.emociones,
            currentCustomEmotions = state.customEmotions,
            currentDreamType = state.tipo,
            dismissedIds = dismissedSuggestionIds
        )
        _uiState.update { current ->
            current.copy(
                narrativeSuggestions = result.chipSuggestions,
                emotionSuggestions = result.emotionSuggestions,
                suggestedDreamType = result.dreamTypeSuggestion
            )
        }
    }

    fun onIntensidadChange(value: Int) {
        markEdited { it.copy(intensidad = value.coerceIn(1, 5)) }
    }

    fun onClaridadChange(value: Int) {
        markEdited { it.copy(claridad = value.coerceIn(1, 5)) }
    }

    fun onCalidadChange(value: Int) {
        markEdited { it.copy(calidadSueno = value.coerceIn(1, 5)) }
    }

    fun addEtiqueta(tag: String) {
        val cleaned = tag.trim().removePrefix("#")
        if (cleaned.isEmpty()) return
        markEdited { state ->
            if (state.etiquetas.any { it.equals(cleaned, ignoreCase = true) }) state
            else state.copy(etiquetas = state.etiquetas + cleaned)
        }
        refreshNarrativeSuggestions()
    }

    fun removeEtiqueta(tag: String) {
        markEdited { it.copy(etiquetas = it.etiquetas - tag) }
        refreshNarrativeSuggestions()
    }

    fun addPersona(person: String) {
        val cleaned = person.trim()
        if (cleaned.isEmpty()) return
        markEdited { state ->
            if (state.personas.any { it.equals(cleaned, ignoreCase = true) }) state
            else state.copy(personas = state.personas + cleaned)
        }
        refreshNarrativeSuggestions()
    }

    fun removePersona(person: String) {
        markEdited { it.copy(personas = it.personas - person) }
        refreshNarrativeSuggestions()
    }

    fun addLugar(place: String) {
        val cleaned = place.trim()
        if (cleaned.isEmpty()) return
        markEdited { state ->
            if (state.lugares.any { it.equals(cleaned, ignoreCase = true) }) state
            else state.copy(lugares = state.lugares + cleaned)
        }
        refreshNarrativeSuggestions()
    }

    fun removeLugar(place: String) {
        markEdited { it.copy(lugares = it.lugares - place) }
        refreshNarrativeSuggestions()
    }

    fun onNotasChange(value: String) {
        markEdited { it.copy(notas = value) }
    }

    fun discardDraft() {
        viewModelScope.launch {
            hasUserEdited = false
            dreamRepository.deleteDraft(draftKey)
            if (dreamId != null) {
                val existing = dreamRepository.getDreamById(dreamId)
                if (existing != null) {
                    _uiState.update { state ->
                        state.copy(
                            titulo = existing.titulo,
                            relato = existing.relato,
                            fechaHora = existing.fechaHora,
                            tipo = existing.tipo,
                            customType = existing.customType,
                            emociones = existing.emociones,
                            customEmotions = existing.customEmotions,
                            intensidad = existing.intensidad,
                            claridad = existing.claridad,
                            calidadSueno = existing.calidadSueno,
                            etiquetas = existing.etiquetas,
                            personas = existing.personas,
                            lugares = existing.lugares,
                            notas = existing.notas,
                            draftStatus = DraftStatus.NONE,
                            draftRecovered = false
                        )
                    }
                    dismissedSuggestionIds = emptySet()
                    analyzedRelato.value = existing.relato
                    refreshNarrativeSuggestions()
                    return@launch
                }
            }
            val settings = settingsRepository.settingsFlow.first()
            dismissedSuggestionIds = emptySet()
            analyzedRelato.value = ""
            _uiState.update { state ->
                DreamEditorUiState(
                    isEditing = false,
                    isLoading = false,
                    tipo = settings.defaultDreamType,
                    savedCustomTypes = state.savedCustomTypes,
                    savedCustomEmotions = state.savedCustomEmotions,
                    tagSuggestions = state.tagSuggestions,
                    peopleSuggestions = state.peopleSuggestions,
                    placeSuggestions = state.placeSuggestions
                )
            }
            refreshRealitySuggestion()
        }
    }

    suspend fun transcribeAudio(audioFile: File): Result<String> {
        val settings = settingsRepository.settingsFlow.first()
        if (settings.apiBaseUrl.isBlank() && settings.altApiBaseUrl.isBlank()) {
            return Result.failure(
                IllegalStateException("Configura la URL del servidor en Ajustes para transcribir.")
            )
        }
        return dreamRepository.transcribeAudio(
            audioFile = audioFile,
            primaryUrl = settings.apiBaseUrl,
            altUrl = settings.altApiBaseUrl,
            token = settings.apiToken
        )
    }

    fun saveDream(onSaved: (String) -> Unit) {
        val current = _uiState.value
        if (current.titulo.isBlank() && current.relato.isBlank()) {
            _uiState.update {
                it.copy(validationError = "Escribe al menos un título o un relato para guardar el sueño.")
            }
            return
        }
        if (current.isSaving) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, validationError = null) }
            isSavedToDreams = true
            val resolvedTitle = current.titulo.trim().ifBlank {
                current.relato.trim().lineSequence().firstOrNull()?.take(48).orEmpty()
                    .ifBlank { "Sueño sin título" }
            }
            val now = System.currentTimeMillis()
            val dream = Dream(
                id = current.id,
                titulo = resolvedTitle,
                relato = current.relato.trim(),
                fechaHora = current.fechaHora,
                tipo = current.tipo,
                customType = current.customType.trim(),
                emociones = current.emociones,
                customEmotions = current.customEmotions,
                intensidad = current.intensidad,
                claridad = current.claridad,
                etiquetas = current.etiquetas,
                personas = current.personas,
                lugares = current.lugares,
                calidadSueno = current.calidadSueno,
                notas = current.notas.trim(),
                createdAt = current.createdAt,
                updatedAt = now,
                deleted = current.deleted,
                syncStatus = SyncStatus.PENDING
            )
            dreamRepository.saveDream(dream)
            dreamRepository.deleteDraft(draftKey)
            _uiState.update {
                it.copy(
                    isSaving = false,
                    draftStatus = DraftStatus.NONE,
                    draftRecovered = false
                )
            }
            onSaved(dream.id)
        }
    }

    private suspend fun persistDraft(state: DreamEditorUiState) {
        val draft = state.toDreamDraft(draftKey)
        if (hasMeaningfulContent(draft)) {
            dreamRepository.saveDraft(draft)
            _uiState.update { it.copy(draftStatus = DraftStatus.SAVED) }
        } else {
            dreamRepository.deleteDraft(draftKey)
            _uiState.update { it.copy(draftStatus = DraftStatus.NONE, draftRecovered = false) }
        }
    }

    override fun onCleared() {
        val current = _uiState.value
        if (!current.isLoading && hasUserEdited && !isSavedToDreams) {
            val draft = current.toDreamDraft(draftKey)
            if (hasMeaningfulContent(draft)) {
                CoroutineScope(NonCancellable + Dispatchers.IO).launch {
                    dreamRepository.saveDraft(draft)
                }
            }
        }
        super.onCleared()
    }

    private fun mergeSuggestions(used: List<String>, defaults: List<String>): List<String> {
        val seen = HashSet<String>()
        return buildList {
            used.forEach { item ->
                if (seen.add(item.lowercase())) add(item)
            }
            defaults.forEach { item ->
                if (seen.add(item.lowercase())) add(item)
            }
        }
    }

    private fun hasMeaningfulContent(draft: DreamDraft): Boolean {
        return draft.titulo.isNotBlank() ||
            draft.relato.isNotBlank() ||
            draft.notas.isNotBlank() ||
            draft.etiquetas.isNotEmpty() ||
            draft.personas.isNotEmpty() ||
            draft.lugares.isNotEmpty() ||
            draft.emociones.isNotEmpty() ||
            draft.customEmotions.isNotEmpty()
    }

    private fun DreamEditorUiState.toDreamDraft(key: String) = DreamDraft(
        draftKey = key,
        dreamId = id,
        titulo = titulo,
        relato = relato,
        fechaHora = fechaHora,
        tipo = tipo,
        customType = customType,
        emociones = emociones,
        customEmotions = customEmotions,
        intensidad = intensidad,
        claridad = claridad,
        etiquetas = etiquetas,
        personas = personas,
        lugares = lugares,
        calidadSueno = calidadSueno,
        notas = notas
    )

    private fun DreamEditorUiState.toDraftSnapshot(): List<Any?> = listOf(
        titulo,
        relato,
        fechaHora,
        tipo,
        customType,
        emociones,
        customEmotions,
        intensidad,
        claridad,
        calidadSueno,
        etiquetas,
        personas,
        lugares,
        notas
    )

    companion object {
        fun factory(
            dreamId: String?,
            dreamRepository: DreamRepository,
            settingsRepository: SettingsRepository,
            realityCheckRepository: RealityCheckRepository? = null,
            suggestionPreferencesRepository: SuggestionPreferencesRepository? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DreamEditorViewModel(
                    dreamId = dreamId,
                    dreamRepository = dreamRepository,
                    settingsRepository = settingsRepository,
                    realityCheckRepository = realityCheckRepository,
                    suggestionPreferencesRepository = suggestionPreferencesRepository
                ) as T
            }
        }
    }
}
