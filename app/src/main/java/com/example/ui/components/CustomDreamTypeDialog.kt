package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.domain.model.CustomDreamType
import com.example.domain.model.DreamType

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomDreamTypeDialog(
    initialName: String = "",
    initialColorHex: String = CustomDreamType.PRESET_COLOR_HEXES.first(),
    isEditing: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (name: String, colorHex: String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var selectedHex by remember(initialColorHex) {
        mutableStateOf(
            initialColorHex.takeIf { it.isNotBlank() } ?: CustomDreamType.PRESET_COLOR_HEXES.first()
        )
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isEditing) "Editar tipo de sueño" else "Nuevo tipo de sueño")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(32)
                        errorText = null
                    },
                    label = { Text("Nombre del tipo") },
                    placeholder = { Text("Ej. Preclaro, De viaje...") },
                    singleLine = true,
                    isError = errorText != null,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_dream_type_name_input")
                )
                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Text(
                    text = "Color identificador",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CustomDreamType.PRESET_COLOR_HEXES.forEachIndexed { idx, hex ->
                        val swatchColor = parseHexColorOrDefault(hex)
                        val isSelected = selectedHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface
                                    else Color.White.copy(alpha = 0.25f),
                                    shape = CircleShape
                                )
                                .clickable(role = Role.RadioButton) { selectedHex = hex }
                                .semantics {
                                    contentDescription = "Color ${idx + 1} $hex"
                                }
                                .testTag("custom_dream_type_color_$idx"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = Color(0xFF0B0E18),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                DreamTypeBadge(
                    type = DreamType.NORMAL,
                    customTypeName = name.trim().ifBlank { "Vista previa" },
                    customTypeColorHex = selectedHex
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = name.trim()
                    if (clean.isEmpty()) {
                        errorText = "Escribe un nombre para el tipo."
                    } else {
                        onSave(clean, selectedHex)
                    }
                },
                modifier = Modifier.testTag("save_custom_dream_type_button")
            ) {
                Text(if (isEditing) "Guardar" else "Crear")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
