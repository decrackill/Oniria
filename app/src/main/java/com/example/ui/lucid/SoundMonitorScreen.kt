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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.domain.model.DuplicateNoiseCleanupSummary
import com.example.domain.model.SleepMonitorSensitivity
import com.example.domain.model.SleepSoundCategory
import com.example.domain.model.SleepSoundCleanupPlanner
import com.example.domain.model.SleepSoundEvent
import com.example.domain.model.SleepSoundMonitorConfig
import com.example.domain.model.SleepSoundRetentionPolicy
import com.example.sleep.BatteryMonitorStatus
import com.example.sleep.BatteryStatusReader
import com.example.ui.components.SubtleStarfieldBackground
import com.example.ui.settings.AppPermissionsHelper
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.SyncedEmerald
import com.example.ui.util.formatTimeOnly
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SoundMonitorScreen(
    uiState: SoundMonitorUiState,
    onBackClick: () -> Unit,
    onStartMonitorClick: () -> Unit,
    onStopMonitorClick: () -> Unit,
    onStandaloneDelayChange: (Int) -> Unit,
    onEndTimeEnabledChange: (Boolean) -> Unit,
    onEndTimeChange: (Int, Int) -> Unit,
    onAutoStartWithLucidNightChange: (Boolean) -> Unit,
    onSensitivityChange: (SleepMonitorSensitivity) -> Unit,
    onClipDurationChange: (Int) -> Unit,
    onMinPauseSecondsChange: (Int) -> Unit,
    onMaxClipsPerHourChange: (Int) -> Unit,
    onRetentionPolicyChange: (SleepSoundRetentionPolicy) -> Unit,
    onMaxStorageMbChange: (Int) -> Unit,
    onToggleDeleteUnmarkedAfterWake: (Boolean) -> Unit,
    onRequestNoiseCleanupPreview: () -> Unit,
    onDismissNoiseCleanupPreview: () -> Unit,
    onConfirmNoiseCleanup: () -> Unit,
    onDeleteAllEvents: () -> Unit,
    onSelectCategoryFilter: (SleepSoundCategory?) -> Unit,
    onToggleStarredFilter: () -> Unit,
    onPlayOrStopEvent: (SleepSoundEvent) -> Unit,
    onToggleStarEvent: (SleepSoundEvent) -> Unit,
    onDeleteEvent: (SleepSoundEvent) -> Unit,
    onLoadMoreEvents: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier,
    batteryStatusOverride: BatteryMonitorStatus? = null
) {
    val context = LocalContext.current
    var showMicRationale by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }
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
            batteryStatusOverride ?: BatteryMonitorStatus(100, true, false)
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

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            onStartMonitorClick()
        }
    }

    val effectiveLowBatteryWarning = uiState.runtimeState.lowBatteryWarning ||
        (batteryStatusOverride?.isLowAndUnplugged ?: batteryStatus.isLowAndUnplugged)
    val effectiveBatteryPercent = if (uiState.runtimeState.isServiceRunning) {
        uiState.runtimeState.batteryPercent
    } else {
        batteryStatusOverride?.percent ?: batteryStatus.percent
    }

    val listState = rememberLazyListState()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "Monitor de sonidos",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Detecta y clasifica sonidos nocturnos en tu dispositivo sin conexión.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("sound_monitor_screen_subtitle")
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.testTag("sound_monitor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver"
                        )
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
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            SubtleStarfieldBackground(
                alphaMultiplier = 0.85f,
                nebulaAccent = MoonLavender
            )

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .navigationBarsPadding()
                    .testTag("sound_monitor_lazy_column")
            ) {
                if (uiState.statusMessage != null) {
                    item(key = "status_banner", contentType = "banner") {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = uiState.statusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onDismissMessage) {
                                    Text("Cerrar")
                                }
                            }
                        }
                    }
                }

                // 1. Hero control card: Start/Stop + Tonight Event Counter + Delay + Optional End Time
                item(key = "hero_control", contentType = "hero") {
                    SoundMonitorControlCard(
                        uiState = uiState,
                        hasMicPermission = hasMicPermission,
                        lowBatteryWarning = effectiveLowBatteryWarning,
                        batteryPercent = effectiveBatteryPercent,
                        onPrimaryActionClick = {
                            if (uiState.runtimeState.isServiceRunning) {
                                onStopMonitorClick()
                            } else if (!hasMicPermission) {
                                showMicRationale = true
                            } else {
                                onStartMonitorClick()
                            }
                        },
                        onRequestMicPermission = { showMicRationale = true },
                        onStandaloneDelayChange = onStandaloneDelayChange,
                        onEndTimeEnabledChange = onEndTimeEnabledChange,
                        onOpenEndTimePicker = { showEndTimePicker = true }
                    )
                }

                // 2. Settings card: sensitivity, min pause, max/hour, clip duration, Lucid Night link, Xiaomi
                item(key = "detection_settings", contentType = "settings") {
                    SoundMonitorDetectionSettingsCard(
                        config = uiState.config,
                        onSensitivityChange = onSensitivityChange,
                        onClipDurationChange = onClipDurationChange,
                        onMinPauseSecondsChange = onMinPauseSecondsChange,
                        onMaxClipsPerHourChange = onMaxClipsPerHourChange,
                        onAutoStartWithLucidNightChange = onAutoStartWithLucidNightChange
                    )
                }

                // 3. Auto-cleanup & Clean constant noise / duplicates button
                if (uiState.isInitialLoading) {
                    item(key = "loading_card", contentType = "loading") {
                        SleepSoundMonitorLoadingCard()
                    }
                } else {
                    item(key = "cleanup_card", contentType = "cleanup") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Dedicated button to clean old constant-noise & duplicate clips
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, StarlightGold.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.CleaningServices,
                                                contentDescription = null,
                                                tint = StarlightGold,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Limpiar ruido constante y duplicados",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Text(
                                            text = "Elimina fragmentos antiguos de ruido constante o ráfagas seguidas (< 30 s) sin tocar tus favoritos con estrella.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        OutlinedButton(
                                            onClick = onRequestNoiseCleanupPreview,
                                            enabled = !uiState.isAnalyzingNoiseCleanup && uiState.totalEventsCount > 0,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .minimumInteractiveComponentSize()
                                                .testTag("sound_clean_noise_duplicates_button")
                                        ) {
                                            if (uiState.isAnalyzingNoiseCleanup) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                    color = LucidCyan
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text("Analizando...")
                                            } else {
                                                Text("Buscar y limpiar duplicados")
                                            }
                                        }
                                    }
                                }

                                SleepSoundAutoCleanupSection(
                                    config = uiState.config,
                                    usedStorageBytes = uiState.usedStorageBytes,
                                    totalEventsCount = uiState.totalEventsCount,
                                    pendingWakeupReviewEvents = uiState.pendingWakeupReviewEvents,
                                    nowMillis = uiState.nowMillis,
                                    onRetentionPolicyChange = onRetentionPolicyChange,
                                    onMaxStorageMbChange = onMaxStorageMbChange,
                                    onToggleDeleteUnmarkedAfterWake = onToggleDeleteUnmarkedAfterWake,
                                    onToggleStarEvent = onToggleStarEvent,
                                    onDeleteAllEvents = onDeleteAllEvents
                                )
                            }
                        }
                    }

                    // 4. Paged timeline header & rows
                    item(key = "timeline_header", contentType = "timeline_header") {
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
                                    totalCount = uiState.totalEventsCount,
                                    summary = uiState.summary,
                                    selectedCategoryFilter = uiState.selectedCategoryFilter,
                                    starredOnlyFilter = uiState.starredOnlyFilter,
                                    onSelectCategoryFilter = onSelectCategoryFilter,
                                    onToggleStarredOnlyFilter = onToggleStarredFilter
                                )
                                if (uiState.totalEventsCount > 0 && uiState.pagedEvents.isEmpty()) {
                                    Text(
                                        text = "Ningún evento coincide con el filtro actual.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.pagedEvents.isNotEmpty()) {
                        items(
                            items = uiState.pagedEvents,
                            key = { event -> event.id },
                            contentType = { "sound_event_row" }
                        ) { event ->
                            SleepSoundEventRow(
                                event = event,
                                isPlaying = uiState.playingEventId == event.id,
                                onPlayOrStopEvent = onPlayOrStopEvent,
                                onToggleStarEvent = onToggleStarEvent,
                                onDeleteEvent = onDeleteEvent
                            )
                        }

                        if (uiState.hasMoreEvents || uiState.isLoadingMore) {
                            item(key = "sound_load_more_footer", contentType = "load_more") {
                                LaunchedEffect(
                                    uiState.pagedEvents.size,
                                    uiState.hasMoreEvents,
                                    uiState.isLoadingMore
                                ) {
                                    if (uiState.hasMoreEvents && !uiState.isLoadingMore) {
                                        onLoadMoreEvents()
                                    }
                                }
                                SleepSoundLoadMoreFooter(
                                    loadedCount = uiState.pagedEvents.size,
                                    totalFilteredCount = uiState.filteredEventsCount
                                        .coerceAtLeast(uiState.pagedEvents.size),
                                    isLoadingMore = uiState.isLoadingMore,
                                    onLoadMore = onLoadMoreEvents
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMicRationale) {
        SleepSoundMicRationaleDialog(
            onDismiss = { showMicRationale = false },
            onAllow = {
                showMicRationale = false
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        )
    }

    if (showEndTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = uiState.config.endHour,
            initialMinute = uiState.config.endMinute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showEndTimePicker = false },
            title = { Text("Hora de fin del monitor") },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEndTimeChange(timePickerState.hour, timePickerState.minute)
                        showEndTimePicker = false
                    },
                    modifier = Modifier.testTag("sound_end_time_confirm_button")
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndTimePicker = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    uiState.noiseCleanupPreview?.let { preview ->
        NoiseCleanupConfirmDialog(
            summary = preview,
            onDismiss = onDismissNoiseCleanupPreview,
            onConfirm = onConfirmNoiseCleanup
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundMonitorControlCard(
    uiState: SoundMonitorUiState,
    hasMicPermission: Boolean,
    lowBatteryWarning: Boolean,
    batteryPercent: Int,
    onPrimaryActionClick: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onStandaloneDelayChange: (Int) -> Unit,
    onEndTimeEnabledChange: (Boolean) -> Unit,
    onOpenEndTimePicker: () -> Unit
) {
    val runtime = uiState.runtimeState
    val config = uiState.config
    val endTimeLabel = remember(config.endHour, config.endMinute) {
        String.format(Locale.getDefault(), "%02d:%02d", config.endHour, config.endMinute)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sound_monitor_control_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (runtime.isServiceRunning) LucidCyan.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.GraphicEq,
                    contentDescription = null,
                    tint = LucidCyan,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (runtime.isServiceRunning) {
                            if (runtime.isWaitingDelay) "En espera de inicio"
                            else runtime.coordinatorPauseLabel.ifBlank { "Escuchando" }
                        } else {
                            "Monitor detenido"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (runtime.isServiceRunning) LucidCyan else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (runtime.isServiceRunning) {
                            runtime.statusText.ifBlank { "Analizando en segundo plano" }
                        } else {
                            "Funciona por sí solo, sin activar alarmas ni Noche lúcida."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Tonight counter + hourly rate + discarded noise counter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MonitorMetricTile(
                    value = "${uiState.eventsTonightCount}",
                    label = "Esta noche",
                    accent = if (uiState.hasExcessiveEventsTonight) StarlightGold else LucidCyan,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sound_tonight_count_tile")
                )
                MonitorMetricTile(
                    value = "${runtime.clipsThisHour}/${config.maxClipsPerHour}",
                    label = "Última hora",
                    accent = if (runtime.clipsThisHour >= config.maxClipsPerHour) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MoonLavender
                    },
                    modifier = Modifier.weight(1f)
                )
                MonitorMetricTile(
                    value = "${runtime.discardedNoiseCount}",
                    label = "Descartados",
                    accent = SyncedEmerald,
                    modifier = Modifier.weight(1f)
                )
            }

            // Excessive events warning banner
            if (uiState.hasExcessiveEventsTonight) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sound_excessive_events_warning")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Se detectaron demasiados eventos (${uiState.eventsTonightCount} esta noche). Prueba bajar la sensibilidad, aumentar la pausa entre fragmentos o limpiar duplicados.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            if (lowBatteryWarning) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("sound_low_battery_warning")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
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
                            text = "Batería baja ($batteryPercent%) y sin cargar. Conecta el cargador para que el sistema no detenga el monitor.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            if (runtime.isServiceRunning && !runtime.isWaitingDelay) {
                Text(
                    text = String.format(
                        Locale.getDefault(),
                        "Nivel actual: %.0f dB · Fondo móvil (60 s): %.0f dB",
                        runtime.currentDb,
                        runtime.noiseFloorDb
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!hasMicPermission && !runtime.isServiceRunning) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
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
                                text = "Necesita permiso de micrófono para escuchar picos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TextButton(onClick = onRequestMicPermission) {
                            Text("Permitir")
                        }
                    }
                }
            }

            // Primary Start / Stop button
            Button(
                onClick = onPrimaryActionClick,
                colors = if (runtime.isServiceRunning) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag(
                        if (runtime.isServiceRunning) "sound_stop_monitor_button"
                        else "sound_start_monitor_button"
                    )
            ) {
                Icon(
                    imageVector = if (runtime.isServiceRunning) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (runtime.isServiceRunning) "Detener monitor" else "Iniciar monitor",
                    style = MaterialTheme.typography.titleSmall
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Optional start delay (0..60 min, default 0)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Retraso de inicio (opcional)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (config.standaloneStartDelayMinutes == 0) {
                            "Inmediato"
                        } else {
                            "${config.standaloneStartDelayMinutes} min"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = LucidCyan,
                        modifier = Modifier.testTag("sound_standalone_delay_text")
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SleepSoundMonitorConfig.STANDALONE_DELAY_PRESETS_MINUTES.forEach { preset ->
                        FilterChip(
                            selected = config.standaloneStartDelayMinutes == preset,
                            onClick = { onStandaloneDelayChange(preset) },
                            label = { Text(if (preset == 0) "0 min" else "$preset min") },
                            modifier = Modifier.testTag("sound_standalone_delay_$preset")
                        )
                    }
                }
            }

            // Optional end time
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Hora de fin automática (opcional)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (config.endTimeEnabled) {
                            "Se detendrá a las $endTimeLabel"
                        } else {
                            "Sin hora límite; se detiene manualmente"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (config.endTimeEnabled) {
                        OutlinedButton(
                            onClick = onOpenEndTimePicker,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sound_end_time_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccessTime,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(endTimeLabel)
                        }
                    }
                    Switch(
                        checked = config.endTimeEnabled,
                        onCheckedChange = onEndTimeEnabledChange,
                        modifier = Modifier.testTag("sound_end_time_switch")
                    )
                }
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
                        text = "100% local con YAMNet sin conexión. Solo graba cuando un ruido supera el fondo móvil de 60 s durante ≥ 0,5 s y nunca mientras la app reproduce audio.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundMonitorDetectionSettingsCard(
    config: SleepSoundMonitorConfig,
    onSensitivityChange: (SleepMonitorSensitivity) -> Unit,
    onClipDurationChange: (Int) -> Unit,
    onMinPauseSecondsChange: (Int) -> Unit,
    onMaxClipsPerHourChange: (Int) -> Unit,
    onAutoStartWithLucidNightChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sound_detection_settings_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Ajustes de detección",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Sensitivity
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Sensibilidad",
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

            // Minimum pause between clips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pausa mínima entre fragmentos",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${config.minPauseBetweenClipsSeconds} s",
                        style = MaterialTheme.typography.titleSmall,
                        color = LucidCyan,
                        modifier = Modifier.testTag("sound_min_pause_text")
                    )
                }
                Text(
                    text = "Evita grabar docenas de clips seguidos ante un ruido prolongado. Los eventos seguidos se unen en uno solo.",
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
                            onMinPauseSecondsChange(
                                (config.minPauseBetweenClipsSeconds - 5)
                                    .coerceAtLeast(SleepSoundMonitorConfig.MIN_PAUSE_SECONDS)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "Reducir pausa")
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SleepSoundMonitorConfig.MIN_PAUSE_PRESETS_SECONDS.forEach { preset ->
                            FilterChip(
                                selected = config.minPauseBetweenClipsSeconds == preset,
                                onClick = { onMinPauseSecondsChange(preset) },
                                label = { Text("${preset}s") },
                                modifier = Modifier.testTag("sound_min_pause_chip_$preset")
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            onMinPauseSecondsChange(
                                (config.minPauseBetweenClipsSeconds + 5)
                                    .coerceAtMost(SleepSoundMonitorConfig.MAX_PAUSE_SECONDS)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Aumentar pausa")
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Max clips per hour
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Máximo de fragmentos por hora",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${config.maxClipsPerHour}/h",
                        style = MaterialTheme.typography.titleSmall,
                        color = StarlightGold,
                        modifier = Modifier.testTag("sound_max_per_hour_text")
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SleepSoundMonitorConfig.MAX_PER_HOUR_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = config.maxClipsPerHour == preset,
                            onClick = { onMaxClipsPerHourChange(preset) },
                            label = { Text("$preset/h") },
                            modifier = Modifier.testTag("sound_max_per_hour_chip_$preset")
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Clip duration
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Duración base del fragmento",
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
                    text = "Incluye 3 s previos. Si varios ruidos ocurren seguidos, se unen hasta ${config.maxMergedClipSeconds} s.",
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
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Optional link with Lucid Night (OFF by default)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Iniciar también con Noche lúcida",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Desactivado por defecto. Si lo activas, «Me voy a dormir» iniciará también el monitor.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.autoStartWithLucidNight,
                    onCheckedChange = onAutoStartWithLucidNightChange,
                    modifier = Modifier.testTag("sound_auto_start_lucid_switch")
                )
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
}

@Composable
private fun MonitorMetricTile(
    value: String,
    label: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = accent,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NoiseCleanupConfirmDialog(
    summary: DuplicateNoiseCleanupSummary,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val sizeText = remember(summary.totalBytesToFree) {
        SleepSoundCleanupPlanner.formatStorageBytesEs(summary.totalBytesToFree)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("sound_clean_noise_confirm_dialog"),
        title = { Text("¿Limpiar ${summary.totalCount} fragmentos?") },
        text = {
            Text(
                "Se eliminarán ${summary.constantNoiseCount} de ruido constante o silencio y ${summary.duplicateBurstCount} duplicados seguidos (liberando $sizeText). Tus fragmentos marcados con estrella no se tocarán."
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("sound_clean_noise_confirm_button")
            ) {
                Text("Limpiar ahora")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
