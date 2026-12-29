package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.core.graphics.toColorInt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.domain.model.CustomDreamType
import com.example.domain.model.Dream
import com.example.domain.model.DreamType
import com.example.domain.model.SyncStatus
import com.example.ui.theme.ErrorRose
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.LucidCyanContainer
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.NightmareCoral
import com.example.ui.theme.NightmareCoralContainer
import com.example.ui.theme.NormalIndigo
import com.example.ui.theme.NormalIndigoContainer
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.RecurrentViolet
import com.example.ui.theme.RecurrentVioletContainer
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.SyncedEmerald

data class DreamTypeVisuals(
    val accent: Color,
    val container: Color,
    val icon: ImageVector
)

fun parseHexColorOrDefault(hex: String?, fallback: Color = MoonLavender): Color {
    if (hex.isNullOrBlank()) return fallback
    return runCatching {
        Color(hex.trim().toColorInt())
    }.getOrDefault(fallback)
}

fun customDreamTypeVisuals(colorHex: String?): DreamTypeVisuals {
    val accent = parseHexColorOrDefault(colorHex, MoonLavender)
    return DreamTypeVisuals(
        accent = accent,
        container = accent.copy(alpha = 0.20f),
        icon = Icons.Filled.Label
    )
}

fun dreamVisualsFor(
    dream: Dream,
    customTypes: List<CustomDreamType> = emptyList()
): DreamTypeVisuals {
    if (dream.customType.isNotBlank()) {
        val hex = customTypes.firstOrNull {
            it.name.equals(dream.customType.trim(), ignoreCase = true)
        }?.colorHex
        return customDreamTypeVisuals(hex)
    }
    return dreamTypeVisuals(dream.tipo)
}

fun dreamTypeVisuals(type: DreamType): DreamTypeVisuals = when (type) {
    DreamType.NORMAL -> DreamTypeVisuals(
        accent = NormalIndigo,
        container = NormalIndigoContainer,
        icon = Icons.Filled.Bedtime
    )
    DreamType.LUCIDO -> DreamTypeVisuals(
        accent = LucidCyan,
        container = LucidCyanContainer,
        icon = Icons.Filled.AutoAwesome
    )
    DreamType.PESADILLA -> DreamTypeVisuals(
        accent = NightmareCoral,
        container = NightmareCoralContainer,
        icon = Icons.Filled.WarningAmber
    )
    DreamType.RECURRENTE -> DreamTypeVisuals(
        accent = RecurrentViolet,
        container = RecurrentVioletContainer,
        icon = Icons.Filled.Loop
    )
    DreamType.RARO -> DreamTypeVisuals(
        accent = Color(0xFFB39DDB),
        container = Color(0xFF2D2246),
        icon = Icons.Filled.QuestionMark
    )
    DreamType.VIVIDO -> DreamTypeVisuals(
        accent = Color(0xFF4DD0E1),
        container = Color(0xFF143840),
        icon = Icons.Filled.Visibility
    )
    DreamType.VUELO -> DreamTypeVisuals(
        accent = Color(0xFF81D4FA),
        container = Color(0xFF18364A),
        icon = Icons.Filled.Flight
    )
    DreamType.FALSO_DESPERTAR -> DreamTypeVisuals(
        accent = Color(0xFFFFB74D),
        container = Color(0xFF473014),
        icon = Icons.Filled.Timer
    )
    DreamType.PARALISIS -> DreamTypeVisuals(
        accent = Color(0xFFE57373),
        container = Color(0xFF471F24),
        icon = Icons.Filled.HourglassTop
    )
    DreamType.PROFETICO -> DreamTypeVisuals(
        accent = StarlightGold,
        container = Color(0xFF433315),
        icon = Icons.Filled.Flare
    )
    DreamType.NOSTALGICO -> DreamTypeVisuals(
        accent = Color(0xFFCE93D8),
        container = Color(0xFF3A2342),
        icon = Icons.Filled.History
    )
    DreamType.EROTICO -> DreamTypeVisuals(
        accent = Color(0xFFF48FB1),
        container = Color(0xFF472033),
        icon = Icons.Filled.Favorite
    )
    DreamType.INFANCIA -> DreamTypeVisuals(
        accent = SyncedEmerald,
        container = Color(0xFF163A30),
        icon = Icons.Filled.ChildCare
    )
    DreamType.DIFUNTOS -> DreamTypeVisuals(
        accent = Color(0xFFB0BEC5),
        container = Color(0xFF252E38),
        icon = Icons.Filled.NightsStay
    )
    DreamType.ANSIEDAD -> DreamTypeVisuals(
        accent = Color(0xFFFFAB76),
        container = Color(0xFF462A19),
        icon = Icons.Filled.Psychology
    )
    DreamType.FRAGMENTADO -> DreamTypeVisuals(
        accent = Color(0xFF90CAF9),
        container = Color(0xFF1C3047),
        icon = Icons.Filled.BrokenImage
    )
}

@Composable
fun DreamTypeBadge(
    type: DreamType,
    modifier: Modifier = Modifier,
    customTypeName: String = "",
    customTypeColorHex: String? = null
) {
    val isCustom = customTypeName.isNotBlank()
    val visuals = if (isCustom) customDreamTypeVisuals(customTypeColorHex) else dreamTypeVisuals(type)
    val label = if (isCustom) customTypeName.trim() else type.labelEs
    Surface(
        modifier = modifier,
        color = visuals.container,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, visuals.accent.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = visuals.icon,
                contentDescription = null,
                tint = visuals.accent,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = visuals.accent
            )
        }
    }
}

@Composable
fun SyncStatusBadge(
    status: SyncStatus,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val (color, icon) = when (status) {
        SyncStatus.PENDING -> PendingAmber to Icons.Filled.CloudQueue
        SyncStatus.SYNCED -> SyncedEmerald to Icons.Filled.CloudDone
        SyncStatus.ERROR -> ErrorRose to Icons.Filled.ErrorOutline
    }
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 3.dp else 5.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = status.labelEs,
                tint = color,
                modifier = Modifier.size(13.dp)
            )
            if (!compact) {
                Text(
                    text = status.labelEs,
                    style = MaterialTheme.typography.labelSmall,
                    color = color
                )
            }
        }
    }
}

@Composable
fun CompactMetricDots(
    label: String,
    value: Int,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (step in 1..5) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            if (step <= value) accentColor
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                )
            }
        }
    }
}

@Composable
fun RatingSelector(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    accentColor: Color,
    lowLabel: String,
    highLabel: String,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$value / 5",
                style = MaterialTheme.typography.labelLarge,
                color = accentColor
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (score in 1..5) {
                val selected = score == value
                val filled = score <= value
                val containerColor by animateColorAsState(
                    targetValue = when {
                        selected -> accentColor
                        filled -> accentColor.copy(alpha = 0.22f)
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    label = "rating_bg_$score"
                )
                val textColor = when {
                    selected -> MaterialTheme.colorScheme.background
                    filled -> accentColor
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(containerColor)
                        .border(
                            width = 1.dp,
                            color = if (filled) accentColor.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable(role = Role.RadioButton) { onValueChange(score) }
                        .testTag("${testTagPrefix}_$score"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = score.toString(),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = textColor
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = lowLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = highLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipInputSection(
    title: String,
    placeholder: String,
    items: List<String>,
    suggestions: List<String>,
    onAddItem: (String) -> Unit,
    onRemoveItem: (String) -> Unit,
    leadingIcon: ImageVector,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    var draft by remember { mutableStateOf("") }

    fun submitDraft() {
        val cleaned = draft.trim()
        if (cleaned.isNotEmpty()) {
            onAddItem(cleaned)
            draft = ""
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = { Text(placeholder) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submitDraft() }),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("${testTagPrefix}_input")
            )
            FilledTonalIconButton(
                onClick = { submitDraft() },
                enabled = draft.isNotBlank(),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("${testTagPrefix}_add_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Añadir $title"
                )
            }
        }

        if (items.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items.forEach { item ->
                    InputChip(
                        selected = true,
                        onClick = { onRemoveItem(item) },
                        label = { Text(item) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Quitar $item",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = InputChipDefaults.inputChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }
        }

        val query = draft.trim()
        val remainingSuggestions = suggestions
            .filter { sug -> items.none { it.equals(sug, ignoreCase = true) } }
            .filter { sug -> query.isEmpty() || sug.contains(query, ignoreCase = true) }
            .take(8)
        if (remainingSuggestions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                remainingSuggestions.forEach { suggestion ->
                    AssistChip(
                        onClick = {
                            onAddItem(suggestion)
                            if (query.isNotEmpty()) draft = ""
                        },
                        label = {
                            Text(
                                text = "+ $suggestion",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }
    }
}
