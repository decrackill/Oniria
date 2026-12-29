package com.example.ui.editor

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.model.CustomDreamType
import com.example.domain.model.DreamEmotion
import com.example.domain.model.DreamType
import com.example.domain.model.NarrativeSuggestion
import com.example.domain.model.SuggestionTargetCategory
import com.example.ui.components.ChipInputSection
import com.example.ui.components.CustomDreamTypeDialog
import com.example.ui.components.RatingSelector
import com.example.ui.components.customDreamTypeVisuals
import com.example.ui.components.dreamTypeVisuals
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.StarlightGold
import com.example.ui.util.formatDateOnly
import com.example.ui.util.formatTimeOnly
import java.io.File
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DreamEditorScreen(
    uiState: DreamEditorUiState,
    onBackClick: () -> Unit,
    onTituloChange: (String) -> Unit,
    onRelatoChange: (String) -> Unit,
    onRelatoDictationFinished: (String) -> Unit = onRelatoChange,
    onFechaHoraChange: (Long) -> Unit,
    onTipoChange: (DreamType) -> Unit,
    onCustomTypeSelected: (String) -> Unit = {},
    onCreateCustomDreamType: (String, String) -> Unit = { _, _ -> },
    onToggleEmotion: (DreamEmotion) -> Unit,
    onToggleCustomEmotion: (String) -> Unit = {},
    onAddCustomEmotion: (String) -> Unit = {},
    onAcceptNarrativeSuggestion: (NarrativeSuggestion, SuggestionTargetCategory?) -> Unit = { _, _ -> },
    onDismissNarrativeSuggestion: (NarrativeSuggestion) -> Unit = {},
    onIntensidadChange: (Int) -> Unit,
    onClaridadChange: (Int) -> Unit,
    onCalidadChange: (Int) -> Unit,
    onAddEtiqueta: (String) -> Unit,
    onRemoveEtiqueta: (String) -> Unit,
    onAddPersona: (String) -> Unit,
    onRemovePersona: (String) -> Unit,
    onAddLugar: (String) -> Unit,
    onRemoveLugar: (String) -> Unit,
    onNotasChange: (String) -> Unit,
    onDiscardDraft: () -> Unit,
    onTranscribeAudio: suspend (File) -> Result<String>,
    onSaveClick: () -> Unit,
    autoStartDictation: Boolean = false,
    onApplyRealitySuggestion: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showNewCustomTypeDialog by remember { mutableStateOf(false) }
    var permissionDeniedMessage by remember { mutableStateOf<String?>(null) }
    var savedCursorForDictation by remember { mutableStateOf<Int?>(null) }

    var relatoFieldValue by remember {
        mutableStateOf(
            TextFieldValue(
                text = uiState.relato,
                selection = TextRange(uiState.relato.length)
            )
        )
    }

    LaunchedEffect(uiState.relato) {
        if (uiState.relato != relatoFieldValue.text) {
            relatoFieldValue = TextFieldValue(
                text = uiState.relato,
                selection = TextRange(uiState.relato.length)
            )
        }
    }

    val latestRelatoFieldValue by rememberUpdatedState(relatoFieldValue)
    val latestOnRelatoDictationFinished by rememberUpdatedState(onRelatoDictationFinished)
    val latestOnTranscribeAudio by rememberUpdatedState(onTranscribeAudio)

    val appContext = context.applicationContext
    val dictationController = remember(appContext, uiState.id) {
        AudioDictationController(
            context = appContext,
            dreamId = uiState.id,
            onTranscribeAudio = { file -> latestOnTranscribeAudio(file) },
            onCommitText = { dictatedSegment ->
                val current = latestRelatoFieldValue
                val currentSelection = if (current.selection.collapsed) {
                    current.selection.start
                } else {
                    maxOf(current.selection.start, current.selection.end)
                }
                val cursorIndex = (savedCursorForDictation ?: currentSelection)
                    .coerceIn(0, current.text.length)
                savedCursorForDictation = null
                val (updatedText, newCursor) = DictationTextInserter.insertAtCursor(
                    currentText = current.text,
                    cursorPosition = cursorIndex,
                    dictatedSegment = dictatedSegment
                )
                relatoFieldValue = TextFieldValue(
                    text = updatedText,
                    selection = TextRange(newCursor)
                )
                latestOnRelatoDictationFinished(updatedText)
            }
        )
    }

    DisposableEffect(dictationController) {
        onDispose {
            dictationController.release()
        }
    }

    fun captureCursorAndCloseKeyboard() {
        val currentSelection = if (relatoFieldValue.selection.collapsed) {
            relatoFieldValue.selection.start
        } else {
            maxOf(relatoFieldValue.selection.start, relatoFieldValue.selection.end)
        }
        savedCursorForDictation = currentSelection.coerceIn(0, relatoFieldValue.text.length)
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    fun startRecordingClosedKeyboard() {
        captureCursorAndCloseKeyboard()
        dictationController.startRecording()
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedMessage = null
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            dictationController.startRecording()
        } else {
            savedCursorForDictation = null
            permissionDeniedMessage =
                "Permiso de micrófono denegado. Actívalo para grabar el relato."
        }
    }

    fun toggleDictation() {
        if (dictationController.isTranscribing) return
        permissionDeniedMessage = null
        if (dictationController.isRecording) {
            dictationController.stopRecordingAndTranscribe(scope)
        } else {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPermission) {
                startRecordingClosedKeyboard()
            } else {
                captureCursorAndCloseKeyboard()
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    var autoDictationHandled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(autoStartDictation, uiState.isLoading) {
        if (autoStartDictation && !uiState.isLoading && !autoDictationHandled) {
            autoDictationHandled = true
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPermission) {
                startRecordingClosedKeyboard()
            } else {
                captureCursorAndCloseKeyboard()
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(
                            if (uiState.isEditing) R.string.edit_dream else R.string.new_dream
                        ),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                },
                actions = {
                    Button(
                        onClick = {
                            if (dictationController.isRecording) {
                                dictationController.stopRecordingWithoutUpload()
                            }
                            onSaveClick()
                        },
                        enabled = !uiState.isSaving && !uiState.isLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .testTag("save_dream_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.save))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (uiState.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    AnimatedVisibility(visible = uiState.draftStatus != DraftStatus.NONE || uiState.draftRecovered) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when {
                                        uiState.draftStatus == DraftStatus.SAVING -> "Guardando borrador…"
                                        uiState.draftRecovered -> "Borrador recuperado automáticamente"
                                        else -> "Borrador guardado automáticamente"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        dictationController.discardPendingAudio()
                                        onDiscardDraft()
                                    },
                                    modifier = Modifier.testTag("discard_draft_button")
                                ) {
                                    Text("Descartar")
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = uiState.validationError != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = uiState.validationError.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                            )
                        }
                    }

                    // Sección: Esencia y fecha
                    EditorSectionCard(title = "Esencia del sueño") {
                        OutlinedTextField(
                            value = uiState.titulo,
                            onValueChange = onTituloChange,
                            label = { Text("Título") },
                            placeholder = { Text("Ej. La biblioteca bajo el océano") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = editorFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dream_title_input")
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .weight(1.4f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { showDatePicker = true }
                                    .testTag("date_picker_button"),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CalendarToday,
                                        contentDescription = "Seleccionar fecha",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = formatDateOnly(uiState.fechaHora),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier
                                    .weight(0.9f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { showTimePicker = true }
                                    .testTag("time_picker_button"),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AccessTime,
                                        contentDescription = "Seleccionar hora",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = formatTimeOnly(uiState.fechaHora),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Tipo de sueño",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DreamType.entries.forEach { type ->
                                val selected = uiState.customType.isBlank() && uiState.tipo == type
                                val visuals = dreamTypeVisuals(type)
                                FilterChip(
                                    selected = selected,
                                    onClick = { onTipoChange(type) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = visuals.icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(type.labelEs) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = visuals.container,
                                        selectedLabelColor = visuals.accent,
                                        selectedLeadingIconColor = visuals.accent
                                    ),
                                    modifier = Modifier.testTag("type_option_${type.name.lowercase()}")
                                )
                            }
                            uiState.savedCustomTypes.forEach { ct ->
                                val selected = uiState.customType.equals(ct.name, ignoreCase = true)
                                val visuals = customDreamTypeVisuals(ct.colorHex)
                                val safeKey = ct.name.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                                FilterChip(
                                    selected = selected,
                                    onClick = { onCustomTypeSelected(ct.name) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = visuals.icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(ct.name) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = visuals.container,
                                        selectedLabelColor = visuals.accent,
                                        selectedLeadingIconColor = visuals.accent
                                    ),
                                    modifier = Modifier.testTag("type_option_custom_$safeKey")
                                )
                            }
                            FilterChip(
                                selected = false,
                                onClick = { showNewCustomTypeDialog = true },
                                label = { Text("+ Otro") },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    labelColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("add_custom_dream_type_chip")
                            )
                        }
                        if (uiState.customType.isBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = uiState.tipo.shortDescEs,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (showNewCustomTypeDialog) {
                            CustomDreamTypeDialog(
                                onDismiss = { showNewCustomTypeDialog = false },
                                onSave = { name, hex ->
                                    onCreateCustomDreamType(name, hex)
                                    showNewCustomTypeDialog = false
                                }
                            )
                        }
                        SuggestedDreamTypeBanner(
                            suggestion = uiState.suggestedDreamType,
                            onAccept = { onAcceptNarrativeSuggestion(it, SuggestionTargetCategory.DREAM_TYPE) },
                            onDismiss = onDismissNarrativeSuggestion
                        )
                        val suggestion = uiState.practicedRealitySuggestion
                        if (uiState.tipo == DreamType.LUCIDO && suggestion != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                color = LucidCyan.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, LucidCyan.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lucid_reality_suggestion_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Prueba de realidad practicada en esos días (${suggestion.practiceCount} veces)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = LucidCyan
                                    )
                                    Text(
                                        text = suggestion.challengeText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.testTag("lucid_reality_suggestion_text")
                                    )
                                    val alreadyIncluded = uiState.notas.contains(
                                        suggestion.challengeText,
                                        ignoreCase = true
                                    )
                                    TextButton(
                                        onClick = onApplyRealitySuggestion,
                                        enabled = !alreadyIncluded,
                                        modifier = Modifier
                                            .align(Alignment.End)
                                            .testTag("apply_lucid_reality_suggestion_button")
                                    ) {
                                        Text(
                                            if (alreadyIncluded) "Anotada en notas"
                                            else "Añadir a notas del sueño"
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Sección: El relato
                    EditorSectionCard(title = "Relato") {
                        AnimatedVisibility(visible = dictationController.isRecording) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                                    .testTag("dictation_live_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.error)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Grabando audio (.m4a)… ${
                                                DictationTextInserter.formatDuration(
                                                    dictationController.recordingSeconds
                                                )
                                            }",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = "Pulsa detener para transcribir e insertar en el cursor.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                                alpha = 0.9f
                                            )
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            dictationController.stopRecordingAndTranscribe(scope)
                                        },
                                        modifier = Modifier.testTag("stop_dictation_button")
                                    ) {
                                        Text("Detener")
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = dictationController.isTranscribing) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                                    .testTag("dictation_transcribing_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Transcribiendo audio…",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = "Enviando grabación al servidor (espera hasta 3 minutos).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(
                                                alpha = 0.9f
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        val activeError = permissionDeniedMessage ?: dictationController.errorMessage
                        val showPendingBanner = !dictationController.isRecording &&
                            !dictationController.isTranscribing &&
                            (activeError != null || dictationController.hasPendingAudio)

                        AnimatedVisibility(visible = showPendingBanner) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                                    .testTag("dictation_error_banner")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = activeError
                                            ?: "Hay un audio .m4a pendiente de transcribir.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (dictationController.hasPendingAudio) {
                                            TextButton(
                                                onClick = {
                                                    permissionDeniedMessage = null
                                                    dictationController.discardPendingAudio()
                                                },
                                                modifier = Modifier.testTag("discard_audio_button")
                                            ) {
                                                Text(
                                                    text = "Descartar audio",
                                                    color = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                            }
                                            TextButton(
                                                onClick = {
                                                    permissionDeniedMessage = null
                                                    dictationController.retryPendingTranscription(scope)
                                                },
                                                modifier = Modifier.testTag("retry_transcribe_button")
                                            ) {
                                                Text("Reintentar")
                                            }
                                        } else {
                                            TextButton(
                                                onClick = {
                                                    permissionDeniedMessage = null
                                                    dictationController.clearError()
                                                }
                                            ) {
                                                Text("Cerrar")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = relatoFieldValue,
                            onValueChange = { newValue ->
                                if (!dictationController.isRecording) {
                                    savedCursorForDictation = null
                                    relatoFieldValue = newValue
                                    if (newValue.text != uiState.relato) {
                                        onRelatoChange(newValue.text)
                                    }
                                }
                            },
                            readOnly = dictationController.isRecording,
                            placeholder = {
                                Text("Describe lo que ocurrió, sensaciones, diálogos, colores o transiciones…")
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { toggleDictation() },
                                    enabled = !dictationController.isTranscribing,
                                    modifier = Modifier.testTag("relato_mic_button")
                                ) {
                                    Icon(
                                        imageVector = if (dictationController.isRecording) {
                                            Icons.Filled.Stop
                                        } else {
                                            Icons.Filled.Mic
                                        },
                                        contentDescription = if (dictationController.isRecording) {
                                            "Detener grabación"
                                        } else {
                                            "Grabar relato en audio"
                                        },
                                        tint = if (dictationController.isRecording) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                                }
                            },
                            minLines = 5,
                            maxLines = 12,
                            shape = RoundedCornerShape(14.dp),
                            colors = editorFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dream_story_input")
                        )
                    }

                    // Sección: Emociones agrupadas y propias
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        GroupedEmotionsSection(
                            selectedEmotions = uiState.emociones,
                            selectedCustomEmotions = uiState.customEmotions,
                            savedCustomEmotions = uiState.savedCustomEmotions,
                            emotionSuggestions = uiState.emotionSuggestions,
                            onToggleEmotion = onToggleEmotion,
                            onToggleCustomEmotion = onToggleCustomEmotion,
                            onAddCustomEmotion = onAddCustomEmotion,
                            onAcceptEmotionSuggestion = { suggestion ->
                                onAcceptNarrativeSuggestion(suggestion, suggestion.category)
                            },
                            onDismissEmotionSuggestion = onDismissNarrativeSuggestion,
                            modifier = Modifier.padding(18.dp)
                        )
                    }

                    // Sección: Métricas 1-5
                    EditorSectionCard(title = "Métricas del sueño") {
                        RatingSelector(
                            label = "Intensidad emocional",
                            value = uiState.intensidad,
                            onValueChange = onIntensidadChange,
                            accentColor = StarlightGold,
                            lowLabel = "Sutil",
                            highLabel = "Muy intensa",
                            testTagPrefix = "rating_intensidad"
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        RatingSelector(
                            label = "Claridad y detalle",
                            value = uiState.claridad,
                            onValueChange = onClaridadChange,
                            accentColor = LucidCyan,
                            lowLabel = "Difusa",
                            highLabel = "Cristalina",
                            testTagPrefix = "rating_claridad"
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        RatingSelector(
                            label = "Calidad del sueño",
                            value = uiState.calidadSueno,
                            onValueChange = onCalidadChange,
                            accentColor = MoonLavender,
                            lowLabel = "Inquieta",
                            highLabel = "Reparadora",
                            testTagPrefix = "rating_calidad"
                        )
                    }

                    // Sección: Contexto (etiquetas, personas, lugares)
                    EditorSectionCard(title = "Elementos y contexto") {
                        ChipInputSection(
                            title = "Etiquetas",
                            placeholder = "Añadir etiqueta (ej. volar, agua)",
                            items = uiState.etiquetas,
                            suggestions = uiState.tagSuggestions,
                            onAddItem = onAddEtiqueta,
                            onRemoveItem = onRemoveEtiqueta,
                            leadingIcon = Icons.Outlined.Label,
                            testTagPrefix = "tags"
                        )
                        NarrativeSuggestionsUnderTags(
                            suggestions = uiState.narrativeSuggestions,
                            onAccept = onAcceptNarrativeSuggestion,
                            onDismiss = onDismissNarrativeSuggestion
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        ChipInputSection(
                            title = "Personas",
                            placeholder = "Añadir persona presente",
                            items = uiState.personas,
                            suggestions = uiState.peopleSuggestions,
                            onAddItem = onAddPersona,
                            onRemoveItem = onRemovePersona,
                            leadingIcon = Icons.Outlined.Person,
                            testTagPrefix = "people"
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        ChipInputSection(
                            title = "Lugares",
                            placeholder = "Añadir lugar o escenario",
                            items = uiState.lugares,
                            suggestions = uiState.placeSuggestions,
                            onAddItem = onAddLugar,
                            onRemoveItem = onRemoveLugar,
                            leadingIcon = Icons.Outlined.Place,
                            testTagPrefix = "places"
                        )
                    }

                    // Sección: Notas
                    EditorSectionCard(title = "Notas adicionales") {
                        OutlinedTextField(
                            value = uiState.notas,
                            onValueChange = onNotasChange,
                            placeholder = {
                                Text("Posible significado, detonantes del día anterior o señales de realidad…")
                            },
                            minLines = 3,
                            maxLines = 8,
                            shape = RoundedCornerShape(14.dp),
                            colors = editorFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dream_notes_input")
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val currentLocal = remember(uiState.fechaHora) {
            Calendar.getInstance().apply { timeInMillis = uiState.fechaHora }
        }
        val initialUtcMillis = remember(uiState.fechaHora) {
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(
                    currentLocal.get(Calendar.YEAR),
                    currentLocal.get(Calendar.MONTH),
                    currentLocal.get(Calendar.DAY_OF_MONTH)
                )
            }.timeInMillis
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { selectedUtc ->
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = selectedUtc
                            }
                            val updatedLocal = Calendar.getInstance().apply {
                                timeInMillis = uiState.fechaHora
                                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                            }
                            onFechaHoraChange(updatedLocal.timeInMillis)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val currentLocal = remember(uiState.fechaHora) {
            Calendar.getInstance().apply { timeInMillis = uiState.fechaHora }
        }
        val timePickerState = rememberTimePickerState(
            initialHour = currentLocal.get(Calendar.HOUR_OF_DAY),
            initialMinute = currentLocal.get(Calendar.MINUTE),
            is24Hour = true
        )

        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Hora del sueño") },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updatedLocal = Calendar.getInstance().apply {
                            timeInMillis = uiState.fechaHora
                            set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                            set(Calendar.MINUTE, timePickerState.minute)
                        }
                        onFechaHoraChange(updatedLocal.timeInMillis)
                        showTimePicker = false
                    }
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun EditorSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun editorFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
)
