package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.DreamAlias
import com.example.domain.model.SuggestionTargetCategory

@Composable
fun AliasesSettingsCard(
    aliases: List<DreamAlias>,
    onAddAlias: (triggers: String, target: String, category: SuggestionTargetCategory) -> Unit,
    onUpdateAlias: (id: String, triggers: String, target: String, category: SuggestionTargetCategory) -> Unit,
    onDeleteAlias: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingAlias by remember { mutableStateOf<DreamAlias?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_aliases_section"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Alias de sugerencias",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                OutlinedButton(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("add_alias_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Añadir")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Cuando escribas cualquiera de estas palabras en el relato, Oniria sugerirá el nombre y tipo que definas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (aliases.isEmpty()) {
                Text(
                    text = "No tienes alias configurados.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    aliases.forEach { alias ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${alias.targetValue} · ${alias.category.labelEs}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = alias.triggersDisplay(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { editingAlias = alias },
                                    modifier = Modifier.testTag("edit_alias_${alias.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Editar alias ${alias.targetValue}",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteAlias(alias.id) },
                                    modifier = Modifier.testTag("delete_alias_${alias.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Eliminar alias ${alias.targetValue}",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AliasEditDialog(
            initialAlias = null,
            onDismiss = { showCreateDialog = false },
            onSave = { triggers, target, category ->
                onAddAlias(triggers, target, category)
                showCreateDialog = false
            }
        )
    }

    editingAlias?.let { alias ->
        AliasEditDialog(
            initialAlias = alias,
            onDismiss = { editingAlias = null },
            onSave = { triggers, target, category ->
                onUpdateAlias(alias.id, triggers, target, category)
                editingAlias = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AliasEditDialog(
    initialAlias: DreamAlias?,
    onDismiss: () -> Unit,
    onSave: (triggers: String, target: String, category: SuggestionTargetCategory) -> Unit
) {
    var triggersText by remember(initialAlias) {
        mutableStateOf(initialAlias?.triggersDisplay().orEmpty())
    }
    var targetText by remember(initialAlias) {
        mutableStateOf(initialAlias?.targetValue.orEmpty())
    }
    var selectedCategory by remember(initialAlias) {
        mutableStateOf(initialAlias?.category ?: SuggestionTargetCategory.PERSON)
    }

    val categories = listOf(
        SuggestionTargetCategory.PERSON,
        SuggestionTargetCategory.PLACE,
        SuggestionTargetCategory.TAG
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initialAlias == null) "Nuevo alias" else "Editar alias")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = triggersText,
                    onValueChange = { triggersText = it },
                    label = { Text("Palabras en el relato (separadas por coma)") },
                    placeholder = { Text("mamá, madre, mami") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("alias_triggers_input")
                )
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = { Text("Sugerir como") },
                    placeholder = { Text("Mamá") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("alias_target_input")
                )
                Text(
                    text = "Tipo",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            label = { Text(category.labelEs) },
                            modifier = Modifier.testTag("alias_category_${category.name.lowercase()}")
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(triggersText, targetText, selectedCategory) },
                enabled = triggersText.isNotBlank() && targetText.isNotBlank(),
                modifier = Modifier.testTag("save_alias_button")
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun CustomEmotionsSettingsCard(
    customEmotions: List<String>,
    onRenameCustomEmotion: (oldName: String, newName: String) -> Unit,
    onDeleteCustomEmotion: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingEmotion by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_custom_emotions_section"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Mood,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Emociones propias",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Aparecen primero al crear sueños y en filtros. Borrarlas aquí las quita de la lista reutilizable sin eliminarlas de sueños ya guardados.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (customEmotions.isEmpty()) {
                Text(
                    text = "Todavía no creaste emociones propias con \"+ Otra\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    customEmotions.forEach { emotion ->
                        val safeName = emotion.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = emotion,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        editingEmotion = emotion
                                        renameText = emotion
                                    },
                                    modifier = Modifier.testTag("edit_custom_emotion_$safeName")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Editar emoción $emotion",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteCustomEmotion(emotion) },
                                    modifier = Modifier.testTag("delete_custom_emotion_$safeName")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Borrar emoción $emotion",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingEmotion?.let { currentName ->
        AlertDialog(
            onDismissRequest = { editingEmotion = null },
            title = { Text("Editar emoción propia") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Nombre") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_custom_emotion_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = renameText.trim()
                        if (trimmed.isNotEmpty()) {
                            onRenameCustomEmotion(currentName, trimmed)
                            editingEmotion = null
                        }
                    },
                    enabled = renameText.isNotBlank(),
                    modifier = Modifier.testTag("confirm_rename_custom_emotion_button")
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingEmotion = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
