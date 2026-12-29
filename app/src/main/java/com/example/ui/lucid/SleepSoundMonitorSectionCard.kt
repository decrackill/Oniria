package com.example.ui.lucid

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.domain.model.SleepMonitorRuntimeState
import com.example.domain.model.SleepMonitorSensitivity
import com.example.domain.model.SleepSoundCategory
import com.example.domain.model.SleepSoundCleanupPlanner
import com.example.domain.model.SleepSoundEvent
import com.example.domain.model.SleepSoundMonitorConfig
import com.example.domain.model.SleepSoundRetentionPolicy
import com.example.domain.model.SleepSoundTimelineSummary
import com.example.sleep.BatteryMonitorStatus
import com.example.sleep.BatteryStatusReader
import com.example.ui.settings.AppPermissionsHelper
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.SyncedEmerald
import com.example.ui.util.formatTimeOnly
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Full-card entry point retained for standalone rendering & tests.
 * Inside [LucidNightScreen] Monitor tab, use [sleepSoundMonitorLazyItems] so timeline rows
 * are recycled by a single flat `LazyColumn` with stable keys and 20-item pagination.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepSoundMonitorSectionCard(
    config: SleepSoundMonitorConfig,
    runtimeState: SleepMonitorRuntimeState,
    events: List<SleepSoundEvent>,
    filteredEvents: List<SleepSoundEvent>,
    summary: SleepSoundTimelineSummary,
    selectedCategoryFilter: SleepSoundCategory?,
    starredOnlyFilter: Boolean,
    playingEventId: String?,
    onToggleEnabled: (Boolean) -> Unit,
    onStartDelayChange: (Int) -> Unit,
    onSensitivityChange: (SleepMonitorSensitivity) -> Unit,
    onClipDurationChange: (Int) -> Unit,
    onStopMonitorNow: () -> Unit,
    onPlayOrStopEvent: (SleepSoundEvent) -> Unit,
    onToggleStarEvent: (SleepSoundEvent) -> Unit,
    onDeleteEvent: (SleepSoundEvent) -> Unit,
    onSelectCategoryFilter: (SleepSoundCategory?) -> Unit,
    onToggleStarredOnlyFilter: () -> Unit,
    usedStorageBytes: Long = 0L,
    pendingWakeupReviewEvents: List<SleepSoundEvent> = emptyList(),
    nowMillis: Long = System.currentTimeMillis(),
    onRetentionPolicyChange: (SleepSoundRetentionPolicy) -> Unit = {},
    onMaxStorageMbChange: (Int) -> Unit = {},
    onToggleDeleteUnmarkedAfterWake: (Boolean) -> Unit = {},
    onDeleteAllEvents: () -> Unit = {},
    batteryStatusOverride: BatteryMonitorStatus? = null,
    totalEventsCount: Int = if (summary.totalCount > 0) summary.totalCount else events.size,
    filteredEventsCount: Int = filteredEvents.size,
    isInitialLoading: Boolean = false,
    isLoadingMore: Boolean = false,
    hasMore: Boolean = false,
    onLoadMore: () -> Unit = {}
) {
    val context = LocalContext.current
    var showMicExplanationDialog by remember { mutableStateOf(false) }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onToggleEnabled(true)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sleep_sound_monitor_section"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SleepSoundMonitorConfigContent(
                config = config,
                runtimeState = runtimeState,
                batteryStatusOverride = batteryStatusOverride,
                onToggleEnabled = onToggleEnabled,
                onStartDelayChange = onStartDelayChange,
                onSensitivityChange = onSensitivityChange,
                onClipDurationChange = onClipDurationChange,
                onStopMonitorNow = onStopMonitorNow,
                onRequestMicExplanation = { showMicExplanationDialog = true }
            )

            if (isInitialLoading) {
                SleepSoundMonitorLoadingCard()
            } else {
                if (totalEventsCount > 0 || config.enabled || usedStorageBytes > 0L) {
                    SleepSoundAutoCleanupSection(
                        config = config,
                        usedStorageBytes = usedStorageBytes,
                        totalEventsCount = totalEventsCount,
                        pendingWakeupReviewEvents = pendingWakeupReviewEvents,
                        nowMillis = nowMillis,
                        onRetentionPolicyChange = onRetentionPolicyChange,
                        onMaxStorageMbChange = onMaxStorageMbChange,
                        onToggleDeleteUnmarkedAfterWake = onToggleDeleteUnmarkedAfterWake,
                        onToggleStarEvent = onToggleStarEvent,
                        onDeleteAllEvents = onDeleteAllEvents
                    )
                }

                if (totalEventsCount > 0 || config.enabled) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sound_timeline_section"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SleepSoundTimelineHeaderContent(
                            totalCount = totalEventsCount,
                            summary = summary,
                            selectedCategoryFilter = selectedCategoryFilter,
                            starredOnlyFilter = starredOnlyFilter,
                            onSelectCategoryFilter = onSelectCategoryFilter,
                            onToggleStarredOnlyFilter = onToggleStarredOnlyFilter
                        )

                        if (totalEventsCount > 0) {
                            if (filteredEvents.isEmpty()) {
                                Text(
                                    text = "Ningún evento coincide con el filtro actual.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    filteredEvents.forEach { event ->
                                        SleepSoundEventRow(
                                            event = event,
                                            isPlaying = playingEventId == event.id,
                                            onPlayOrStopEvent = onPlayOrStopEvent,
                                            onToggleStarEvent = onToggleStarEvent,
                                            onDeleteEvent = onDeleteEvent
                                        )
                                    }
                                    if (hasMore || isLoadingMore) {
                                        SleepSoundLoadMoreFooter(
                                            loadedCount = filteredEvents.size,
                                            totalFilteredCount = filteredEventsCount.coerceAtLeast(filteredEvents.size),
                                            isLoadingMore = isLoadingMore,
                                            onLoadMore = onLoadMore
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

    if (showMicExplanationDialog) {
        SleepSoundMicRationaleDialog(
            onDismiss = { showMicExplanationDialog = false },
            onAllow = {
                showMicExplanationDialog = false
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        )
    }
}

/**
 * Populates a flat `LazyColumn` on the "Noche lúcida" Monitor tab so only visible audio rows
 * are composed even with thousands of stored clips.
 */
internal fun LazyListScope.sleepSoundMonitorLazyItems(
    config: SleepSoundMonitorConfig,
    runtimeState: SleepMonitorRuntimeState,
    filteredEvents: List<SleepSoundEvent>,
    summary: SleepSoundTimelineSummary,
    totalEventsCount: Int,
    filteredEventsCount: Int,
    isInitialLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    selectedCategoryFilter: SleepSoundCategory?,
    starredOnlyFilter: Boolean,
    playingEventId: String?,
    usedStorageBytes: Long,
    pendingWakeupReviewEvents: List<SleepSoundEvent>,
    nowMillis: Long,
    onToggleEnabled: (Boolean) -> Unit,
    onStartDelayChange: (Int) -> Unit,
    onSensitivityChange: (SleepMonitorSensitivity) -> Unit,
    onClipDurationChange: (Int) -> Unit,
    onStopMonitorNow: () -> Unit,
    onPlayOrStopEvent: (SleepSoundEvent) -> Unit,
    onToggleStarEvent: (SleepSoundEvent) -> Unit,
    onDeleteEvent: (SleepSoundEvent) -> Unit,
    onSelectCategoryFilter: (SleepSoundCategory?) -> Unit,
    onToggleStarredOnlyFilter: () -> Unit,
    onRetentionPolicyChange: (SleepSoundRetentionPolicy) -> Unit,
    onMaxStorageMbChange: (Int) -> Unit,
    onToggleDeleteUnmarkedAfterWake: (Boolean) -> Unit,
    onDeleteAllEvents: () -> Unit,
    onLoadMore: () -> Unit,
    onRequestMicExplanation: () -> Unit,
    batteryStatusOverride: BatteryMonitorStatus? = null
) {
    item(key = "sound_config_card", contentType = "sound_config") {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sleep_sound_monitor_section"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SleepSoundMonitorConfigContent(
                    config = config,
                    runtimeState = runtimeState,
                    batteryStatusOverride = batteryStatusOverride,
                    onToggleEnabled = onToggleEnabled,
                    onStartDelayChange = onStartDelayChange,
                    onSensitivityChange = onSensitivityChange,
                    onClipDurationChange = onClipDurationChange,
                    onStopMonitorNow = onStopMonitorNow,
                    onRequestMicExplanation = onRequestMicExplanation
                )
            }
        }
    }

    if (isInitialLoading) {
        item(key = "sound_loading_card", contentType = "sound_loading") {
            SleepSoundMonitorLoadingCard()
        }
        return
    }

    if (totalEventsCount > 0 || config.enabled || usedStorageBytes > 0L) {
        item(key = "sound_cleanup_card", contentType = "sound_cleanup") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    SleepSoundAutoCleanupSection(
                        config = config,
                        usedStorageBytes = usedStorageBytes,
                        totalEventsCount = totalEventsCount,
                        pendingWakeupReviewEvents = pendingWakeupReviewEvents,
                        nowMillis = nowMillis,
                        onRetentionPolicyChange = onRetentionPolicyChange,
                        onMaxStorageMbChange = onMaxStorageMbChange,
                        onToggleDeleteUnmarkedAfterWake = onToggleDeleteUnmarkedAfterWake,
                        onToggleStarEvent = onToggleStarEvent,
                        onDeleteAllEvents = onDeleteAllEvents
                    )
                }
            }
        }
    }

    if (totalEventsCount > 0 || config.enabled) {
        item(key = "sound_timeline_header", contentType = "sound_timeline_header") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sound_timeline_section"),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SleepSoundTimelineHeaderContent(
                        totalCount = totalEventsCount,
                        summary = summary,
                        selectedCategoryFilter = selectedCategoryFilter,
                        starredOnlyFilter = starredOnlyFilter,
                        onSelectCategoryFilter = onSelectCategoryFilter,
                        onToggleStarredOnlyFilter = onToggleStarredOnlyFilter
                    )
                    if (totalEventsCount > 0 && filteredEvents.isEmpty()) {
                        Text(
                            text = "Ningún evento coincide con el filtro actual.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (filteredEvents.isNotEmpty()) {
            items(
                items = filteredEvents,
                key = { event -> event.id },
                contentType = { "sound_event_row" }
            ) { event ->
                SleepSoundEventRow(
                    event = event,
                    isPlaying = playingEventId == event.id,
                    onPlayOrStopEvent = onPlayOrStopEvent,
                    onToggleStarEvent = onToggleStarEvent,
                    onDeleteEvent = onDeleteEvent
                )
            }

            if (hasMore || isLoadingMore) {
                item(key = "sound_load_more_footer", contentType = "sound_load_more") {
                    LaunchedEffect(filteredEvents.size, hasMore, isLoadingMore) {
                        if (hasMore && !isLoadingMore) {
                            onLoadMore()
                        }
                    }
                    SleepSoundLoadMoreFooter(
                        loadedCount = filteredEvents.size,
                        totalFilteredCount = filteredEventsCount.coerceAtLeast(filteredEvents.size),
                        isLoadingMore = isLoadingMore,
                        onLoadMore = onLoadMore
                    )
                }
            }
        }
    }
}

@Composable
internal fun SleepSoundMonitorLoadingCard(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sound_loading_indicator"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = LucidCyan
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Cargando...",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Leyendo metadatos locales del monitor en segundo plano.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun SleepSoundLoadMoreFooter(
    loadedCount: Int,
    totalFilteredCount: Int,
    isLoadingMore: Boolean,
    onLoadMore: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isLoadingMore) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .testTag("sound_load_more_loading")
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = LucidCyan
                )
                Text(
                    text = "Cargando más...",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            OutlinedButton(
                onClick = onLoadMore,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("sound_load_more_button")
            ) {
                Text(
                    text = "Cargar más ($loadedCount de $totalFilteredCount)",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SleepSoundMonitorConfigContent(
    config: SleepSoundMonitorConfig,
    runtimeState: SleepMonitorRuntimeState,
    batteryStatusOverride: BatteryMonitorStatus?,
    onToggleEnabled: (Boolean) -> Unit,
    onStartDelayChange: (Int) -> Unit,
    onSensitivityChange: (SleepMonitorSensitivity) -> Unit,
    onClipDurationChange: (Int) -> Unit,
    onStopMonitorNow: () -> Unit,
    onRequestMicExplanation: () -> Unit
) {
    val context = LocalContext.current
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var batteryStatus by remember {
        mutableStateOf(
            batteryStatusOverride ?: BatteryMonitorStatus(
                percent = 100,
                isCharging = true,
                isLowAndUnplugged = false
            )
        )
    }

    LaunchedEffect(batteryStatusOverride) {
        if (batteryStatusOverride == null) {
            batteryStatus = withContext(Dispatchers.IO) {
                BatteryStatusReader.read(context)
            }
        } else {
            batteryStatus = batteryStatusOverride
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasMicPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (batteryStatusOverride == null) {
            batteryStatus = BatteryStatusReader.read(context)
        }
    }

    val effectiveLowBatteryWarning = runtimeState.lowBatteryWarning ||
        (batteryStatusOverride?.isLowAndUnplugged ?: batteryStatus.isLowAndUnplugged)
    val effectiveBatteryPercent = if (runtimeState.isServiceRunning) {
        runtimeState.batteryPercent
    } else {
        batteryStatusOverride?.percent ?: batteryStatus.percent
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Outlined.GraphicEq,
                contentDescription = null,
                tint = LucidCyan,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = "Monitor de sonidos",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Opcional · Desactivado por defecto",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = config.enabled,
            onCheckedChange = { checked ->
                if (checked && !hasMicPermission) {
                    onRequestMicExplanation()
                } else {
                    onToggleEnabled(checked)
                }
            },
            modifier = Modifier.testTag("sound_monitor_enable_switch")
        )
    }

    // Privacy badge
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = SyncedEmerald,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "100% local con YAMNet sin conexión. Solo guarda fragmentos cortos cuando el volumen supera el ruido de fondo; nada se envía sin que lo pidas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (effectiveLowBatteryWarning) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
            modifier = Modifier.testTag("sound_low_battery_warning")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.BatteryAlert,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Batería baja ($effectiveBatteryPercent%) y sin cargar. Conecta el cargador antes de dormir para evitar que el sistema detenga el monitor.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }

    if (config.enabled && !hasMicPermission) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, StarlightGold.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Mic,
                        contentDescription = null,
                        tint = StarlightGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Falta permiso de micrófono para escuchar picos nocturnos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                TextButton(
                    onClick = onRequestMicExplanation,
                    modifier = Modifier.testTag("sound_explain_mic_button")
                ) {
                    Text("Permitir")
                }
            }
        }
    }

    if (runtimeState.isServiceRunning) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, LucidCyan.copy(alpha = 0.45f)),
            modifier = Modifier.testTag("sound_runtime_status_card")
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
                    Text(
                        text = if (runtimeState.isCapturingClip) {
                            "Capturando fragmento..."
                        } else if (runtimeState.coordinatorPauseLabel.isNotBlank()) {
                            runtimeState.coordinatorPauseLabel
                        } else if (runtimeState.isWaitingDelay) {
                            "En espera de inicio"
                        } else {
                            "Escuchando"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = LucidCyan
                    )
                    TextButton(
                        onClick = onStopMonitorNow,
                        modifier = Modifier.testTag("sound_stop_service_button")
                    ) {
                        Text("Detener")
                    }
                }
                Text(
                    text = runtimeState.statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!runtimeState.isWaitingDelay) {
                    Text(
                        text = String.format(
                            Locale.getDefault(),
                            "Nivel actual: %.0f dB · Fondo: %.0f dB · Capturas: %d",
                            runtimeState.currentDb,
                            runtimeState.noiseFloorDb,
                            runtimeState.clipsCapturedTonight
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (config.enabled) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Start delay after "Me voy a dormir"
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Retraso tras «Me voy a dormir»",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Empieza después de ${config.startDelayMinutes} min (por defecto 20 min) y termina con «Terminar noche» o la última alarma.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutlinedButton(
                    onClick = {
                        onStartDelayChange((config.startDelayMinutes - 5).coerceAtLeast(0))
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("sound_delay_minus_button")
                ) {
                    Icon(Icons.Filled.Remove, contentDescription = "Reducir retraso")
                }
                Text(
                    text = "${config.startDelayMinutes} min",
                    style = MaterialTheme.typography.titleMedium,
                    color = LucidCyan,
                    modifier = Modifier.testTag("sound_delay_value_text")
                )
                OutlinedButton(
                    onClick = {
                        onStartDelayChange((config.startDelayMinutes + 5).coerceAtMost(120))
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("sound_delay_plus_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Aumentar retraso")
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(0, 10, 20, 30).forEach { preset ->
                    FilterChip(
                        selected = config.startDelayMinutes == preset,
                        onClick = { onStartDelayChange(preset) },
                        label = { Text(if (preset == 0) "Inmediato" else "$preset min") },
                        modifier = Modifier.testTag("sound_delay_preset_$preset")
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Sensitivity
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Sensibilidad de detección",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SleepMonitorSensitivity.entries.forEach { sensitivity ->
                    FilterChip(
                        selected = config.sensitivity == sensitivity,
                        onClick = { onSensitivityChange(sensitivity) },
                        label = { Text(sensitivity.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("sound_sensitivity_${sensitivity.id}")
                    )
                }
            }
            Text(
                text = config.sensitivity.description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Clip duration (10..30 s)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Duración de cada fragmento",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${config.clipDurationSeconds} s",
                    style = MaterialTheme.typography.titleSmall,
                    color = StarlightGold,
                    modifier = Modifier.testTag("sound_clip_duration_text")
                )
            }
            Text(
                text = "Entre 10 y 30 s; incluye automáticamente los 3 segundos previos al pico de sonido.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = config.clipDurationSeconds.toFloat(),
                onValueChange = { value ->
                    val snapped = (value / 5f).roundToInt() * 5
                    onClipDurationChange(
                        snapped.coerceIn(
                            SleepSoundMonitorConfig.MIN_CLIP_DURATION_SECONDS,
                            SleepSoundMonitorConfig.MAX_CLIP_DURATION_SECONDS
                        )
                    )
                },
                valueRange = SleepSoundMonitorConfig.MIN_CLIP_DURATION_SECONDS.toFloat()..
                    SleepSoundMonitorConfig.MAX_CLIP_DURATION_SECONDS.toFloat(),
                steps = 3,
                modifier = Modifier.testTag("sound_clip_duration_slider")
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(10, 15, 20, 30).forEach { sec ->
                    FilterChip(
                        selected = config.clipDurationSeconds == sec,
                        onClick = { onClipDurationChange(sec) },
                        label = { Text("$sec s") },
                        modifier = Modifier.testTag("sound_duration_chip_$sec")
                    )
                }
            }
        }

        // Xiaomi / MIUI background notice
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, StarlightGold.copy(alpha = 0.4f)),
            modifier = Modifier.testTag("sound_xiaomi_warning_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = StarlightGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Aviso importante en Xiaomi / MIUI / Poco",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "Para que siga funcionando con la pantalla apagada, activa el Inicio automático y pon la batería de Oniria en «Sin restricciones».",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            AppPermissionsHelper.launchSettingsSafely(
                                context,
                                AppPermissionsHelper.createBatteryOptimizationSettingsIntent()
                            )
                        },
                        modifier = Modifier.testTag("sound_battery_settings_button")
                    ) {
                        Text("Batería sin restricciones")
                    }
                    TextButton(
                        onClick = {
                            AppPermissionsHelper.launchSettingsSafely(
                                context,
                                AppPermissionsHelper.createAppDetailsSettingsIntent(context)
                            )
                        },
                        modifier = Modifier.testTag("sound_app_info_settings_button")
                    ) {
                        Text("Inicio automático")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SleepSoundTimelineHeaderContent(
    totalCount: Int,
    summary: SleepSoundTimelineSummary,
    selectedCategoryFilter: SleepSoundCategory?,
    starredOnlyFilter: Boolean,
    onSelectCategoryFilter: (SleepSoundCategory?) -> Unit,
    onToggleStarredOnlyFilter: () -> Unit
) {
    Text(
        text = "Línea de tiempo al despertar ($totalCount)",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface
    )

    if (totalCount == 0) {
        Text(
            text = "Aún no hay sonidos capturados. Cuando el monitor detecte un pico por encima del ambiente, aparecerán aquí clasificados.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }

    // Summary by type (computed via SQL GROUP BY in Room)
    if (summary.countsByCategory.isNotEmpty()) {
        val maxHourCount = remember(summary.countsByHour) {
            (summary.countsByHour.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.testTag("sound_summary_by_type_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Resumen por tipo",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    summary.countsByCategory.forEach { (category, count) ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "${category.displayName}: $count",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                if (summary.countsByHour.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Por hora",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        summary.countsByHour.forEach { bucket ->
                            val hourLabel = remember(bucket.hourOfDay) {
                                String.format(Locale.getDefault(), "%02d:00", bucket.hourOfDay)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = hourLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(44.dp)
                                )
                                LinearProgressIndicator(
                                    progress = { bucket.count.toFloat() / maxHourCount.toFloat() },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(6.dp),
                                    color = LucidCyan,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                                Text(
                                    text = "${bucket.count}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Filters
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterChip(
            selected = selectedCategoryFilter == null && !starredOnlyFilter,
            onClick = {
                if (selectedCategoryFilter != null) onSelectCategoryFilter(null)
                if (starredOnlyFilter) onToggleStarredOnlyFilter()
            },
            label = { Text("Todos") },
            modifier = Modifier.testTag("sound_filter_all")
        )
        FilterChip(
            selected = starredOnlyFilter,
            onClick = onToggleStarredOnlyFilter,
            label = { Text("★ Favoritos (${summary.starredCount})") },
            modifier = Modifier.testTag("sound_filter_starred")
        )
        summary.countsByCategory.keys.forEach { category ->
            FilterChip(
                selected = selectedCategoryFilter == category,
                onClick = { onSelectCategoryFilter(category) },
                label = { Text(category.displayName) },
                modifier = Modifier.testTag("sound_filter_${category.id}")
            )
        }
    }
}

@Composable
internal fun SleepSoundEventRow(
    event: SleepSoundEvent,
    isPlaying: Boolean,
    onPlayOrStopEvent: (SleepSoundEvent) -> Unit,
    onToggleStarEvent: (SleepSoundEvent) -> Unit,
    onDeleteEvent: (SleepSoundEvent) -> Unit
) {
    val timeLabel = remember(event.recordedAtMillis) {
        formatTimeOnly(event.recordedAtMillis)
    }
    val metaLabel = remember(event.durationSeconds, event.fileSizeBytes) {
        if (event.fileSizeBytes > 0L) {
            "${event.durationSeconds} s · ${SleepSoundCleanupPlanner.formatStorageBytesEs(event.fileSizeBytes)}"
        } else {
            "${event.durationSeconds} s"
        }
    }
    val confidenceLabel = remember(event.yamnetLabel, event.confidence) {
        "${event.yamnetLabel} · ${(event.confidence * 100f).roundToInt()}%"
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (event.starred) {
                StarlightGold.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sound_event_row_${event.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = { onPlayOrStopEvent(event) },
                modifier = Modifier.testTag("sound_play_${event.id}")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                    contentDescription = if (isPlaying) "Detener reproducción" else "Reproducir fragmento",
                    tint = LucidCyan
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = metaLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = event.category.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = confidenceLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = { onToggleStarEvent(event) },
                modifier = Modifier.testTag("sound_star_${event.id}")
            ) {
                Icon(
                    imageVector = if (event.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (event.starred) "Quitar estrella" else "Marcar con estrella",
                    tint = if (event.starred) StarlightGold else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = { onDeleteEvent(event) },
                modifier = Modifier.testTag("sound_delete_${event.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Borrar fragmento",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
internal fun SleepSoundMicRationaleDialog(
    onDismiss: () -> Unit,
    onAllow: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Permiso de micrófono para el monitor") },
        text = {
            Text(
                "Oniria analiza el volumen en memoria y solo guarda fragmentos cortos (10 a 30 s) cuando un sonido supera el ruido de fondo. La clasificación con YAMNet ocurre 100% en tu celular, sin internet y sin enviar nada."
            )
        },
        confirmButton = {
            Button(
                onClick = onAllow,
                modifier = Modifier.testTag("sound_mic_rationale_allow_button")
            ) {
                Text("Entendido, permitir")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("sound_mic_rationale_cancel_button")
            ) {
                Text("Cancelar")
            }
        }
    )
}
