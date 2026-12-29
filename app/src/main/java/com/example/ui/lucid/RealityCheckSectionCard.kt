package com.example.ui.lucid

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.BedtimeOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.RealityCheckChallenge
import com.example.domain.model.RealityCheckConfig
import com.example.domain.model.RealityCheckStats
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.SyncedEmerald
import com.example.ui.util.formatTimeOnly
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RealityCheckSectionCard(
    config: RealityCheckConfig,
    challenges: List<RealityCheckChallenge>,
    todayScheduleMillis: List<Long>,
    stats: RealityCheckStats,
    isLucidNightActive: Boolean,
    isDndActive: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleSleepMode: (Boolean) -> Unit,
    onDailyCountChange: (Int) -> Unit,
    onStartTimeChange: (Int, Int) -> Unit,
    onEndTimeChange: (Int, Int) -> Unit,
    onAddChallenge: (String) -> Unit,
    onUpdateChallenge: (String, String) -> Unit,
    onDeleteChallenge: (String) -> Unit,
    onRestoreDefaults: () -> Unit,
    onPracticeNowClick: () -> Unit
) {
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var newChallengeText by remember { mutableStateOf("") }
    var editingChallenge by remember { mutableStateOf<RealityCheckChallenge?>(null) }
    var editingText by remember { mutableStateOf("") }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reality_checks_section"),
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
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Visibility,
                        contentDescription = null,
                        tint = LucidCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Pruebas de realidad",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Avisos diurnos aleatorios (mín. 60 min entre sí) sin internet",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = config.enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("rc_enable_switch")
                )
            }

            if (isLucidNightActive || config.sleepModeEnabled || isDndActive) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StarlightGold.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = when {
                            isLucidNightActive -> "Noche lúcida activa: las pruebas de realidad quedan silenciadas hasta terminar la noche."
                            config.sleepModeEnabled -> "Modo dormir activo: avisos pausados temporalmente."
                            else -> "Modo No molestar activo: se respetará el silencio de notificaciones."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                            .testTag("rc_suppression_banner")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Modo dormir toggle
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BedtimeOff,
                            contentDescription = null,
                            tint = MoonLavender,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Modo dormir",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Pausa las notificaciones si duermes de día",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = config.sleepModeEnabled,
                        onCheckedChange = onToggleSleepMode,
                        modifier = Modifier.testTag("rc_sleep_mode_switch")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Avisos por día (3..10)
            Text(
                text = "Avisos por día",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Entre ${RealityCheckConfig.MIN_DAILY_COUNT} y ${RealityCheckConfig.MAX_DAILY_COUNT} retos distintos al azar (por defecto 6).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutlinedButton(
                    onClick = {
                        onDailyCountChange(
                            (config.dailyCount - 1).coerceAtLeast(RealityCheckConfig.MIN_DAILY_COUNT)
                        )
                    },
                    enabled = config.dailyCount > RealityCheckConfig.MIN_DAILY_COUNT,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("rc_count_minus_button")
                ) {
                    Icon(imageVector = Icons.Filled.Remove, contentDescription = "Reducir avisos")
                }
                Text(
                    text = "${config.dailyCount} avisos/día",
                    style = MaterialTheme.typography.titleMedium,
                    color = LucidCyan,
                    modifier = Modifier.testTag("rc_count_value_text")
                )
                OutlinedButton(
                    onClick = {
                        onDailyCountChange(
                            (config.dailyCount + 1).coerceAtMost(RealityCheckConfig.MAX_DAILY_COUNT)
                        )
                    },
                    enabled = config.dailyCount < RealityCheckConfig.MAX_DAILY_COUNT,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("rc_count_plus_button")
                ) {
                    Icon(imageVector = Icons.Filled.Add, contentDescription = "Aumentar avisos")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Horario inicio y fin
            Text(
                text = "Horario de avisos",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TimeWindowButton(
                    label = "Inicio",
                    hour = config.startHour,
                    minute = config.startMinute,
                    testTag = "rc_start_time_button",
                    modifier = Modifier.weight(1f),
                    onClick = { showStartPicker = true }
                )
                TimeWindowButton(
                    label = "Fin",
                    hour = config.endHour,
                    minute = config.endMinute,
                    testTag = "rc_end_time_button",
                    modifier = Modifier.weight(1f),
                    onClick = { showEndPicker = true }
                )
            }

            if (config.enabled && todayScheduleMillis.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = LucidCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Horas de hoy (${todayScheduleMillis.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("rc_today_schedule_chips")
                ) {
                    todayScheduleMillis.forEach { triggerAt ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = formatTimeOnly(triggerAt),
                                style = MaterialTheme.typography.labelMedium,
                                color = LucidCyan,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 14.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            // Estadísticas
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Insights,
                    contentDescription = null,
                    tint = StarlightGold,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Estadísticas de realidad",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatMiniCard(
                    value = "${stats.todayCompleted}",
                    label = "Hoy",
                    accentColor = LucidCyan,
                    testTag = "rc_stat_today",
                    modifier = Modifier.weight(1f)
                )
                StatMiniCard(
                    value = "${stats.currentStreakDays} d",
                    label = "Racha",
                    accentColor = StarlightGold,
                    testTag = "rc_stat_streak",
                    modifier = Modifier.weight(1f)
                )
                StatMiniCard(
                    value = "${stats.attentivePercent}%",
                    label = "Atento",
                    accentColor = SyncedEmerald,
                    testTag = "rc_stat_attentive",
                    modifier = Modifier.weight(1f)
                )
            }

            if (stats.dailyHistory.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("rc_daily_history_row")
                ) {
                    stats.dailyHistory.take(7).forEach { day ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "${day.label}: ${day.completedCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Solo cuentan las pruebas en las que respondas «Lo hice».",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onPracticeNowClick,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rc_practice_now_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Psychology,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Hacer una prueba ahora")
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 14.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            // Lista editable de retos
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Retos (${challenges.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(
                    onClick = onRestoreDefaults,
                    modifier = Modifier.testTag("rc_restore_defaults_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Base")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newChallengeText,
                    onValueChange = { newChallengeText = it },
                    placeholder = { Text("Añadir reto propio…") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rc_new_challenge_input")
                )
                OutlinedButton(
                    onClick = {
                        if (newChallengeText.isNotBlank()) {
                            onAddChallenge(newChallengeText)
                            newChallengeText = ""
                        }
                    },
                    enabled = newChallengeText.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("rc_add_challenge_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PlaylistAdd,
                        contentDescription = "Añadir reto"
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                challenges.forEach { challenge ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = challenge.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("rc_challenge_item_${challenge.id}")
                            )
                            Row {
                                IconButton(
                                    onClick = {
                                        editingChallenge = challenge
                                        editingText = challenge.text
                                    },
                                    modifier = Modifier.testTag("rc_edit_challenge_${challenge.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Editar reto",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (challenges.size > 1) {
                                    IconButton(
                                        onClick = { onDeleteChallenge(challenge.id) },
                                        modifier = Modifier.testTag("rc_delete_challenge_${challenge.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Quitar reto",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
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

    if (showStartPicker) {
        val state = rememberTimePickerState(
            initialHour = config.startHour,
            initialMinute = config.startMinute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showStartPicker = false },
            title = { Text("Hora de inicio") },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = state)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onStartTimeChange(state.hour, state.minute)
                        showStartPicker = false
                    },
                    modifier = Modifier.testTag("rc_confirm_start_time")
                ) { Text("Aceptar") }
            },
            dismissButton = {
                TextButton(onClick = { showStartPicker = false }) { Text("Cancelar") }
            }
        )
    }

    if (showEndPicker) {
        val state = rememberTimePickerState(
            initialHour = config.endHour,
            initialMinute = config.endMinute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showEndPicker = false },
            title = { Text("Hora de fin") },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = state)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onEndTimeChange(state.hour, state.minute)
                        showEndPicker = false
                    },
                    modifier = Modifier.testTag("rc_confirm_end_time")
                ) { Text("Aceptar") }
            },
            dismissButton = {
                TextButton(onClick = { showEndPicker = false }) { Text("Cancelar") }
            }
        )
    }

    editingChallenge?.let { target ->
        AlertDialog(
            onDismissRequest = { editingChallenge = null },
            title = { Text("Editar reto") },
            text = {
                OutlinedTextField(
                    value = editingText,
                    onValueChange = { editingText = it },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rc_edit_challenge_dialog_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (editingText.isNotBlank()) {
                            onUpdateChallenge(target.id, editingText)
                        }
                        editingChallenge = null
                    },
                    modifier = Modifier.testTag("rc_save_edited_challenge_button")
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingChallenge = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun TimeWindowButton(
    label: String,
    hour: Int,
    minute: Int,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = String.format(Locale.getDefault(), "%02d:%02d", hour, minute),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun StatMiniCard(
    value: String,
    label: String,
    accentColor: androidx.compose.ui.graphics.Color,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                modifier = Modifier.testTag(testTag)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
