package com.example.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.DreamEmotion
import com.example.domain.model.EmotionFamily
import com.example.domain.model.NarrativeSuggestion
import com.example.domain.model.SuggestionTargetCategory
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.StarlightGold

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SuggestedDreamTypeBanner(
    suggestion: NarrativeSuggestion?,
    onAccept: (NarrativeSuggestion) -> Unit,
    onDismiss: (NarrativeSuggestion) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = suggestion != null, modifier = modifier) {
        if (suggestion != null) {
            Surface(
                color = MoonLavender.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MoonLavender.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .testTag("suggested_dream_type_banner")
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MoonLavender,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Detectado en el relato",
                            style = MaterialTheme.typography.labelSmall,
                            color = MoonLavender
                        )
                        Text(
                            text = "¿Marcar como ${suggestion.label}?",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    TextButton(
                        onClick = { onAccept(suggestion) },
                        modifier = Modifier.testTag("accept_suggested_dream_type")
                    ) {
                        Text("Aplicar")
                    }
                    IconButton(
                        onClick = { onDismiss(suggestion) },
                        modifier = Modifier.testTag("dismiss_suggested_dream_type")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Descartar sugerencia de tipo",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NarrativeSuggestionsUnderTags(
    suggestions: List<NarrativeSuggestion>,
    onAccept: (NarrativeSuggestion, SuggestionTargetCategory?) -> Unit,
    onDismiss: (NarrativeSuggestion) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = suggestions.isNotEmpty(), modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .testTag("narrative_suggestions_container"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = LucidCyan,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Sugerencias según tu relato",
                    style = MaterialTheme.typography.labelMedium,
                    color = LucidCyan
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                suggestions.forEach { suggestion ->
                    val safeTagId = suggestion.label.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                    if (suggestion.requiresConfirmation) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, StarlightGold.copy(alpha = 0.45f)),
                            modifier = Modifier.testTag("confirm_suggestion_card_$safeTagId")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "¿${suggestion.label}?",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                TextButton(
                                    onClick = { onAccept(suggestion, SuggestionTargetCategory.PERSON) },
                                    modifier = Modifier.testTag("confirm_person_$safeTagId")
                                ) {
                                    Text("Persona")
                                }
                                TextButton(
                                    onClick = { onAccept(suggestion, SuggestionTargetCategory.PLACE) },
                                    modifier = Modifier.testTag("confirm_place_$safeTagId")
                                ) {
                                    Text("Lugar")
                                }
                                IconButton(
                                    onClick = { onDismiss(suggestion) },
                                    modifier = Modifier.testTag("dismiss_suggestion_$safeTagId")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Descartar sugerencia ${suggestion.label}",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        val icon = when (suggestion.category) {
                            SuggestionTargetCategory.PERSON -> Icons.Outlined.Person
                            SuggestionTargetCategory.PLACE -> Icons.Outlined.Place
                            else -> Icons.AutoMirrored.Outlined.Label
                        }
                        Surface(
                            color = LucidCyan.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, LucidCyan.copy(alpha = 0.4f)),
                            modifier = Modifier.testTag("narrative_suggestion_$safeTagId")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp))
                                        .clickable { onAccept(suggestion, suggestion.category) }
                                        .testTag("accept_suggestion_$safeTagId")
                                        .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = suggestion.category.labelEs,
                                        tint = LucidCyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Column {
                                        Text(
                                            text = suggestion.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = suggestion.category.labelEs,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onDismiss(suggestion) },
                                    modifier = Modifier.testTag("dismiss_suggestion_$safeTagId")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Descartar ${suggestion.label}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupedEmotionsSection(
    selectedEmotions: List<DreamEmotion>,
    selectedCustomEmotions: List<String>,
    savedCustomEmotions: List<String>,
    emotionSuggestions: List<NarrativeSuggestion>,
    onToggleEmotion: (DreamEmotion) -> Unit,
    onToggleCustomEmotion: (String) -> Unit,
    onAddCustomEmotion: (String) -> Unit,
    onAcceptEmotionSuggestion: (NarrativeSuggestion) -> Unit,
    onDismissEmotionSuggestion: (NarrativeSuggestion) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var customEmotionText by remember { mutableStateOf("") }

    // Custom emotions ordered first (saved catalog + any selected on this dream, deduplicated)
    val orderedCustomEmotions = remember(savedCustomEmotions, selectedCustomEmotions) {
        val seen = HashSet<String>()
        buildList {
            (savedCustomEmotions + selectedCustomEmotions).forEach { raw ->
                val clean = raw.trim()
                if (clean.isNotEmpty() && seen.add(clean.lowercase())) {
                    add(clean)
                }
            }
        }
    }

    val legacySelected = remember(selectedEmotions) {
        selectedEmotions.filter { it.isLegacy }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Emociones (selección múltiple)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            OutlinedButton(
                onClick = {
                    customEmotionText = ""
                    showAddDialog = true
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("add_custom_emotion_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Otra",
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }

        AnimatedVisibility(visible = emotionSuggestions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Sugeridas según tu relato",
                    style = MaterialTheme.typography.labelMedium,
                    color = LucidCyan
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    emotionSuggestions.forEach { suggestion ->
                        val safeId = suggestion.label.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                        Surface(
                            color = LucidCyan.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, LucidCyan.copy(alpha = 0.4f)),
                            modifier = Modifier.testTag("emotion_suggestion_$safeId")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Row(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp))
                                        .clickable { onAcceptEmotionSuggestion(suggestion) }
                                        .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = LucidCyan,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = suggestion.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    onClick = { onDismissEmotionSuggestion(suggestion) },
                                    modifier = Modifier.testTag("dismiss_emotion_suggestion_$safeId")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Descartar emoción ${suggestion.label}",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Custom emotions always rendered FIRST
        if (orderedCustomEmotions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Tus emociones",
                    style = MaterialTheme.typography.labelMedium,
                    color = StarlightGold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("custom_emotions_group")
                ) {
                    orderedCustomEmotions.forEach { customName ->
                        val selected = selectedCustomEmotions.any { it.equals(customName, ignoreCase = true) }
                        val safeName = customName.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                        FilterChip(
                            selected = selected,
                            onClick = { onToggleCustomEmotion(customName) },
                            label = { Text(customName) },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StarlightGold.copy(alpha = 0.22f),
                                selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                                selectedLeadingIconColor = StarlightGold
                            ),
                            modifier = Modifier.testTag("custom_emotion_chip_$safeName")
                        )
                    }
                }
            }
        }

        // Built-in emotions grouped by family
        EmotionFamily.entries.forEach { family ->
            val familyEmotions = DreamEmotion.selectableByFamily(family)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = family.labelEs,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("emotion_family_${family.name.lowercase()}")
                ) {
                    familyEmotions.forEach { emotion ->
                        val selected = emotion in selectedEmotions
                        FilterChip(
                            selected = selected,
                            onClick = { onToggleEmotion(emotion) },
                            label = { Text(emotion.labelEs) },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("emotion_chip_${emotion.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (legacySelected.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Guardadas anteriormente",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    legacySelected.forEach { emotion ->
                        FilterChip(
                            selected = true,
                            onClick = { onToggleEmotion(emotion) },
                            label = { Text(emotion.labelEs) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("emotion_chip_${emotion.name.lowercase()}")
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Nueva emoción") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Se añadirá a este sueño y quedará guardada para los próximos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = customEmotionText,
                        onValueChange = { customEmotionText = it },
                        label = { Text("Nombre de la emoción") },
                        placeholder = { Text("Ej. Vértigo, Fascinación") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_emotion_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = customEmotionText.trim()
                        if (trimmed.isNotEmpty()) {
                            onAddCustomEmotion(trimmed)
                            showAddDialog = false
                        }
                    },
                    enabled = customEmotionText.isNotBlank(),
                    modifier = Modifier.testTag("confirm_custom_emotion_button")
                ) {
                    Text("Añadir")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
