package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.CustomDreamType
import com.example.ui.components.CustomDreamTypeDialog
import com.example.ui.components.parseHexColorOrDefault

@Composable
fun CustomDreamTypesSettingsCard(
    customDreamTypes: List<CustomDreamType>,
    onCreateCustomDreamType: (name: String, colorHex: String) -> Unit,
    onUpdateCustomDreamType: (id: String, newName: String, newColorHex: String) -> Unit,
    onDeleteCustomDreamType: (id: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingType by remember { mutableStateOf<CustomDreamType?>(null) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_custom_dream_types_section"),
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Label,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Tipos de sueño propios",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                TextButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("settings_add_custom_dream_type_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Nuevo")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Personaliza el nombre y color de tus tipos de sueño creados con \"+ Otro\". Aparecen en filtros, lista y estadísticas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (customDreamTypes.isEmpty()) {
                Text(
                    text = "Todavía no creaste tipos propios. Pulsa \"Nuevo\" o \"+ Otro\" al escribir un sueño.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    customDreamTypes.forEach { ct ->
                        val color = parseHexColorOrDefault(ct.colorHex)
                        val safeName = ct.name.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, color.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                                Text(
                                    text = ct.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { editingType = ct },
                                    modifier = Modifier.testTag("edit_custom_dream_type_$safeName")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Editar tipo ${ct.name}",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteCustomDreamType(ct.id) },
                                    modifier = Modifier.testTag("delete_custom_dream_type_$safeName")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Borrar tipo ${ct.name}",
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
        CustomDreamTypeDialog(
            isEditing = false,
            onDismiss = { showCreateDialog = false },
            onSave = { name, hex ->
                onCreateCustomDreamType(name, hex)
                showCreateDialog = false
            }
        )
    }

    editingType?.let { target ->
        CustomDreamTypeDialog(
            initialName = target.name,
            initialColorHex = target.colorHex,
            isEditing = true,
            onDismiss = { editingType = null },
            onSave = { newName, newHex ->
                onUpdateCustomDreamType(target.id, newName, newHex)
                editingType = null
            }
        )
    }
}
