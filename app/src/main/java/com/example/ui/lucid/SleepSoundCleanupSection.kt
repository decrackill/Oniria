package com.example.ui.lucid

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.SleepSoundCleanupPlanner
import com.example.domain.model.SleepSoundEvent
import com.example.domain.model.SleepSoundMonitorConfig
import com.example.domain.model.SleepSoundRetentionPolicy
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.StarlightGold
import com.example.ui.util.formatTimeOnly
import kotlin.math.ceil

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepSoundAutoCleanupSection(
    config: SleepSoundMonitorConfig,
    usedStorageBytes: Long,
    totalEventsCount: Int,
    pendingWakeupReviewEvents: List<SleepSoundEvent>,
    nowMillis: Long,
    onRetentionPolicyChange: (SleepSoundRetentionPolicy) -> Unit,
    onMaxStorageMbChange: (Int) -> Unit,
    onToggleDeleteUnmarkedAfterWake: (Boolean) -> Unit,
    onToggleStarEvent: (SleepSoundEvent) -> Unit,
    onDeleteAllEvents: () -> Unit
) {
    var showDeleteAllDialog by remember { mutableStateOf(false) }

    val maxBytes = config.maxStorageMb.toLong() * 1024L * 1024L
    val usedFraction = if (maxBytes > 0L) {
        (usedStorageBytes.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val usedFormatted = remember(usedStorageBytes) {
        SleepSoundCleanupPlanner.formatStorageBytesEs(usedStorageBytes)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sound_auto_cleanup_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoDelete,
                contentDescription = null,
                tint = LucidCyan,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(
                    text = "Borrado automático",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Los fragmentos con estrella nunca se borran solos.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Visible storage used indicator
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.testTag("sound_storage_usage_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Storage,
                            contentDescription = null,
                            tint = LucidCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Espacio usado",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "$usedFormatted / ${config.maxStorageMb} MB",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (usedFraction >= 0.9f) MaterialTheme.colorScheme.error else LucidCyan,
                        modifier = Modifier.testTag("sound_storage_usage_text")
                    )
                }
                LinearProgressIndicator(
                    progress = { usedFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    color = if (usedFraction >= 0.9f) MaterialTheme.colorScheme.error else LucidCyan,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Text(
                    text = "Limpieza diaria automática en segundo plano. Al superar el límite se borran primero los «No identificado» y luego los más antiguos.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Retention duration selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Conservar fragmentos",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SleepSoundRetentionPolicy.entries.forEach { policy ->
                    FilterChip(
                        selected = config.retentionPolicy == policy,
                        onClick = { onRetentionPolicyChange(policy) },
                        label = { Text(policy.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("sound_retention_${policy.id}")
                    )
                }
            }
        }

        // Max storage limit selector (default 500 MB)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Límite de almacenamiento (${config.maxStorageMb} MB)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SleepSoundMonitorConfig.STORAGE_LIMIT_PRESETS_MB.forEach { limitMb ->
                    val label = if (limitMb >= 1000) {
                        val gb = limitMb / 1000.0
                        if (limitMb % 1000 == 0) "${limitMb / 1000} GB" else String.format(
                            java.util.Locale.forLanguageTag("es-ES"),
                            "%.1f GB",
                            gb
                        )
                    } else {
                        "$limitMb MB"
                    }
                    FilterChip(
                        selected = config.maxStorageMb == limitMb,
                        onClick = { onMaxStorageMbChange(limitMb) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("sound_storage_limit_$limitMb")
                    )
                }
            }
        }

        // Option: delete unmarked clips 24h after waking up
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "Borrar al despertar lo que no marque",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Al terminar la noche tendrás 24 h para marcar con estrella lo que quieras conservar.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = config.deleteUnmarkedAfterWake,
                onCheckedChange = onToggleDeleteUnmarkedAfterWake,
                modifier = Modifier.testTag("sound_delete_unmarked_switch")
            )
        }

        // Active 24h wake-up review list
        if (config.deleteUnmarkedAfterWake &&
            config.pendingWakeCleanupDeadlineMillis > nowMillis &&
            pendingWakeupReviewEvents.isNotEmpty()
        ) {
            val remainingHours = ceil(
                (config.pendingWakeCleanupDeadlineMillis - nowMillis) / 3_600_000.0
            ).toInt().coerceAtLeast(1)

            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, StarlightGold.copy(alpha = 0.5f)),
                modifier = Modifier.testTag("sound_wakeup_review_banner")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = StarlightGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Revisión de la última noche (${remainingHours} h restantes)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Marca con estrella los fragmentos que quieras guardar; los demás se borrarán automáticamente al cumplirse las 24 h.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    pendingWakeupReviewEvents.take(5).forEach { event ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${formatTimeOnly(event.recordedAtMillis)} · ${event.category.displayName} (${event.durationSeconds} s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onToggleStarEvent(event) },
                                modifier = Modifier.testTag("sound_wakeup_star_${event.id}")
                            ) {
                                Icon(
                                    imageVector = if (event.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                    contentDescription = if (event.starred) "Conservar quitando marca" else "Conservar fragmento",
                                    tint = if (event.starred) StarlightGold else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (pendingWakeupReviewEvents.size > 5) {
                        Text(
                            text = "Y ${pendingWakeupReviewEvents.size - 5} fragmento(s) más en la línea de tiempo inferior.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Delete all button with confirmation dialog
        OutlinedButton(
            onClick = { showDeleteAllDialog = true },
            enabled = totalEventsCount > 0 || usedStorageBytes > 0L,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error
            ),
            border = BorderStroke(
                1.dp,
                if (totalEventsCount > 0 || usedStorageBytes > 0L) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sound_delete_all_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteForever,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "  Borrar todo ($totalEventsCount)",
                style = MaterialTheme.typography.labelLarge
            )
        }
    }

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = { Text("¿Borrar todos los fragmentos?") },
            text = {
                Text(
                    "Se eliminarán todos los fragmentos de audio guardados ($usedFormatted), incluidos los marcados con estrella. Esta acción no se puede deshacer."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAllDialog = false
                        onDeleteAllEvents()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("sound_confirm_delete_all_button")
                ) {
                    Text("Borrar todo")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteAllDialog = false },
                    modifier = Modifier.testTag("sound_cancel_delete_all_button")
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}
