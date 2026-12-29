package com.example.ui.meditation

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BedtimeOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.repository.MeditationConfig
import com.example.domain.model.MeditationContent
import com.example.domain.model.MeditationModeBar
import com.example.domain.model.MeditationSessionRecord
import com.example.domain.model.MeditationStats
import com.example.domain.model.MeditationWeeklyBar
import com.example.domain.model.ThirdEyeBackdropMix
import com.example.domain.model.ThirdEyeFrequency
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.OniriaMotion
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.SyncedEmerald
import com.example.ui.util.formatDreamCardDate
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MeditationMixTabContent(
    uiState: MeditationUiState,
    onThirdEyeMixSelect: (ThirdEyeBackdropMix) -> Unit,
    onThirdEyeVolumeChange: (Float) -> Unit,
    onClearFrequencyClick: () -> Unit,
    onAmbientMixVolumeChange: (Float) -> Unit,
    onVoiceGuideToggle: (Boolean) -> Unit,
    onVoiceGuideVolumeChange: (Float) -> Unit,
    onFadeInSecondsChange: (Int) -> Unit,
    onFadeOutSecondsChange: (Int) -> Unit,
    onSleepTimerSelect: (Int) -> Unit,
    onOpenSoundsTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeFreq = uiState.activeThirdEyeFrequency
    val activeMix = uiState.activeThirdEyeBackdropMix
    val ambientVolume = uiState.config.ambientMixVolume
    val toneVolume = uiState.activeThirdEyeVolume
    val voiceEnabled = uiState.activeVoiceGuideEnabled
    val voiceVolume = uiState.activeVoiceGuideVolume

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Active layers
        MeditationSectionCard(
            icon = Icons.Outlined.Layers,
            title = "Capas activas"
        ) {
            // Layer 1: Ambient / Backdrop
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ambiente de fondo",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${(ambientVolume * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = LucidCyan,
                        modifier = Modifier.testTag("mix_ambient_volume_text")
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThirdEyeBackdropMix.entries.forEach { mix ->
                        FilterChip(
                            selected = activeMix == mix,
                            onClick = { onThirdEyeMixSelect(mix) },
                            label = { Text(mix.labelEs) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("third_eye_mix_${mix.name.lowercase()}")
                        )
                    }
                }
                Slider(
                    value = ambientVolume.coerceIn(0.05f, 1.0f),
                    onValueChange = onAmbientMixVolumeChange,
                    valueRange = 0.05f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = LucidCyan,
                        activeTrackColor = LucidCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mix_ambient_volume_slider")
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )

            // Layer 2: Tone / Instrument / Binaural
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (activeFreq == ThirdEyeFrequency.SILENCE) {
                                "Capa sonora: sin tono extra"
                            } else {
                                activeFreq.labelEs
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Por defecto bajo (22%) para cuidar tu descanso.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "${(toneVolume * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MoonLavender,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .testTag("third_eye_volume_text")
                    )
                }

                Slider(
                    value = toneVolume.coerceIn(0.05f, 0.75f),
                    onValueChange = onThirdEyeVolumeChange,
                    valueRange = 0.05f..0.75f,
                    colors = SliderDefaults.colors(
                        thumbColor = MoonLavender,
                        activeTrackColor = MoonLavender
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("third_eye_volume_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onOpenSoundsTab,
                        modifier = Modifier.testTag("mix_browse_sounds_button")
                    ) {
                        Text("Elegir en Sonidos")
                    }
                    if (activeFreq != ThirdEyeFrequency.SILENCE) {
                        TextButton(
                            onClick = onClearFrequencyClick,
                            modifier = Modifier.testTag("mix_clear_tone_button")
                        ) {
                            Text("Quitar capa")
                        }
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )

            // Layer 3: Voice guide
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Voz guía en español",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Volumen: ${(voiceVolume * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = voiceEnabled,
                        onCheckedChange = onVoiceGuideToggle,
                        modifier = Modifier.testTag("mix_voice_guide_switch")
                    )
                }
                if (voiceEnabled) {
                    Slider(
                        value = voiceVolume.coerceIn(0.10f, 1.0f),
                        onValueChange = onVoiceGuideVolumeChange,
                        valueRange = 0.10f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = LucidCyan,
                            activeTrackColor = LucidCyan
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mix_voice_volume_slider")
                    )
                }
            }
        }

        // Fade-in & Fade-out
        MeditationSectionCard(
            icon = Icons.Outlined.Tune,
            title = "Entrada y salida suave"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Volumen de entrada (fade-in)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${uiState.config.fadeInSeconds} s",
                        style = MaterialTheme.typography.labelLarge,
                        color = LucidCyan,
                        modifier = Modifier.testTag("mix_fade_in_value")
                    )
                }
                Slider(
                    value = uiState.config.fadeInSeconds.toFloat().coerceIn(1f, 10f),
                    onValueChange = { onFadeInSecondsChange(it.roundToInt()) },
                    valueRange = 1f..10f,
                    steps = 8,
                    colors = SliderDefaults.colors(
                        thumbColor = LucidCyan,
                        activeTrackColor = LucidCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mix_fade_in_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Volumen de salida (fade-out)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${uiState.config.fadeOutSeconds} s",
                        style = MaterialTheme.typography.labelLarge,
                        color = MoonLavender,
                        modifier = Modifier.testTag("mix_fade_out_value")
                    )
                }
                Slider(
                    value = uiState.config.fadeOutSeconds.toFloat().coerceIn(1f, 15f),
                    onValueChange = { onFadeOutSecondsChange(it.roundToInt()) },
                    valueRange = 1f..15f,
                    steps = 13,
                    colors = SliderDefaults.colors(
                        thumbColor = MoonLavender,
                        activeTrackColor = MoonLavender
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mix_fade_out_slider")
                )
            }
        }

        // Sleep timer
        MeditationSectionCard(
            icon = Icons.Outlined.BedtimeOff,
            title = "Apagado por temporizador"
        ) {
            Text(
                text = "Apaga el sonido suavemente tras el tiempo elegido en sesiones Libres.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MeditationConfig.SLEEP_TIMER_PRESETS_MINUTES.forEach { mins ->
                    val label = if (mins == 0) "Sin límite" else "$mins min"
                    FilterChip(
                        selected = uiState.config.sleepTimerMinutes == mins,
                        onClick = { onSleepTimerSelect(mins) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("mix_sleep_timer_$mins")
                    )
                }
            }
        }
    }
}

@Composable
internal fun MeditationHistoryTabContent(
    uiState: MeditationUiState,
    onSyncNowClick: () -> Unit,
    onDeleteSession: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        MeditationStatsCard(stats = uiState.stats)

        if (uiState.historyCharts.weeklyMinutes.isNotEmpty()) {
            WeeklyMinutesBarChartCard(
                bars = uiState.historyCharts.weeklyMinutes,
                reducedMotion = reducedMotion
            )
        }

        if (uiState.historyCharts.byMode.isNotEmpty()) {
            ModeDistributionBarsCard(
                bars = uiState.historyCharts.byMode,
                reducedMotion = reducedMotion
            )
        }

        MeditationSectionCard(
            icon = Icons.Outlined.History,
            title = "Historial de sesiones"
        ) {
            if (uiState.pendingSyncCount > 0 || uiState.syncStatusMessage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = uiState.syncStatusMessage
                            ?: "Pendientes de sincronizar: ${uiState.pendingSyncCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("meditation_sync_status")
                    )
                    if (uiState.pendingSyncCount > 0) {
                        TextButton(
                            onClick = onSyncNowClick,
                            enabled = !uiState.isSyncing,
                            modifier = Modifier.testTag("meditate_sync_now_button")
                        ) {
                            Text(if (uiState.isSyncing) "Sincronizando…" else "Sincronizar")
                        }
                    }
                }
            }

            if (uiState.sessions.isEmpty()) {
                Text(
                    text = "Aún no registras sesiones. Completa una práctica de meditación para iniciar tu racha nocturna.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("meditation_empty_history")
                )
            } else {
                val visibleSessions = remember(uiState.sessions) { uiState.sessions.take(20) }
                Column(
                    modifier = Modifier.animateContentSize(
                        animationSpec = OniriaMotion.finiteSpec(reducedMotion, 260)
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    visibleSessions.forEach { record ->
                        key(record.id) {
                            val onDelete = remember(record.id, onDeleteSession) {
                                { onDeleteSession(record.id) }
                            }
                            MeditationHistoryRow(
                                record = record,
                                onDelete = onDelete
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyMinutesBarChartCard(
    bars: List<MeditationWeeklyBar>,
    reducedMotion: Boolean
) {
    val progress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(bars, reducedMotion) {
        if (reducedMotion) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, animationSpec = tween(550, easing = FastOutSlowInEasing))
        }
    }
    val maxMinutes = max(1f, bars.maxOfOrNull { it.minutes } ?: 1f)
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val barColor = LucidCyan

    MeditationSectionCard(
        icon = Icons.Outlined.BarChart,
        title = "Minutos por semana"
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .testTag("meditation_weekly_chart")
        ) {
            val count = bars.size.coerceAtLeast(1)
            val gap = 12.dp.toPx()
            val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(8.dp.toPx())
            val totalWidth = barWidth * count + gap * (count - 1)
            val startX = (size.width - totalWidth) / 2f

            bars.forEachIndexed { idx, bar ->
                val x = startX + idx * (barWidth + gap)
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(x, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                )
                val fraction = (bar.minutes / maxMinutes).coerceIn(0.04f, 1f) * progress.value
                val h = size.height * fraction
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, size.height - h),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            bars.forEach { bar ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${bar.minutes.roundToInt()}m",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = LucidCyan
                    )
                    Text(
                        text = bar.labelEs,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeDistributionBarsCard(
    bars: List<MeditationModeBar>,
    reducedMotion: Boolean
) {
    val progress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(bars, reducedMotion) {
        if (reducedMotion) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, animationSpec = tween(550, easing = FastOutSlowInEasing))
        }
    }
    val maxMinutes = max(1f, bars.maxOfOrNull { it.minutes } ?: 1f)
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val colors = listOf(MoonLavender, LucidCyan, SyncedEmerald, StarlightGold)

    MeditationSectionCard(
        icon = Icons.Outlined.PieChart,
        title = "Prácticas más usadas"
    ) {
        Column(
            modifier = Modifier.testTag("meditation_mode_chart"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            bars.forEachIndexed { index, item ->
                val accent = colors[index % colors.size]
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = item.mode.titleEs,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${item.count} · ${item.minutes.roundToInt()} min",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                    ) {
                        drawRoundRect(
                            color = trackColor,
                            size = size,
                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                        )
                        val w = size.width * (item.minutes / maxMinutes).coerceIn(0.05f, 1f) * progress.value
                        drawRoundRect(
                            color = accent,
                            size = Size(w, size.height),
                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun MeditationStatsCard(stats: MeditationStats) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MoonLavender.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatTile(
                    value = if (stats.currentStreakDays == 1) "1 día" else "${stats.currentStreakDays} días",
                    label = "Racha actual",
                    accent = StarlightGold,
                    icon = Icons.Outlined.LocalFireDepartment,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("meditation_current_streak")
                )
                StatTile(
                    value = if (stats.bestStreakDays == 1) "1 día" else "${stats.bestStreakDays} días",
                    label = "Mejor racha",
                    accent = MoonLavender,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("meditation_best_streak")
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatTile(
                    value = "${stats.totalSessions}",
                    label = "Sesiones",
                    accent = LucidCyan,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("meditation_total_sessions")
                )
                StatTile(
                    value = "${stats.totalMinutes} min",
                    label = "Minutos",
                    accent = SyncedEmerald,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("meditation_total_minutes")
                )
            }
        }
    }
}

@Composable
private fun StatTile(
    value: String,
    label: String,
    accent: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    color = accent,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun MeditationHistoryRow(
    record: MeditationSessionRecord,
    onDelete: () -> Unit
) {
    val durationLabel = formatSessionDurationLabel(record)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "${record.mode.titleEs} · $durationLabel",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${formatDreamCardDate(record.completedAtMillis)} · ${record.soundscape.labelEs}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("delete_meditation_${record.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Eliminar sesión",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatSessionDurationLabel(record: MeditationSessionRecord): String {
    val totalSeconds = record.completedSeconds.coerceAtLeast(0)
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    val base = when {
        mins <= 0 -> "$secs s"
        secs == 0 -> "$mins min"
        else -> "$mins min $secs s"
    }
    return if (record.durationMinutes == MeditationContent.FREE_DURATION_MINUTES) {
        "Libre · $base"
    } else {
        base
    }
}
