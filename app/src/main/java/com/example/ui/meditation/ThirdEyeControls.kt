package com.example.ui.meditation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.VolumeDown
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.domain.model.MeditationMode
import com.example.domain.model.MeditationSoundGroup
import com.example.domain.model.ThirdEyeBackdropMix
import com.example.domain.model.ThirdEyeFrequency
import com.example.domain.model.ThirdEyeFrequencyCategory
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.OniriaMotion
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.SyncedEmerald
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val DeepIndigoGlow = Color(0xFF4B42B8)
private val SoftIndigoCore = Color(0xFF7B6FE8)

@Composable
fun IndigoThirdEyeVisual(
    selectedFrequency: ThirdEyeFrequency = ThirdEyeFrequency.SILENCE,
    selectedBackdropMix: ThirdEyeBackdropMix = ThirdEyeBackdropMix.SOFT_RAIN,
    isRunning: Boolean,
    isPaused: Boolean,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val pulseMsState = remember { mutableLongStateOf(0L) }

    // Battery-safe: only run per-frame loop while session is actively running, unpaused, motion enabled, and lifecycle STARTED
    LaunchedEffect(isRunning, isPaused, reducedMotion, lifecycleOwner) {
        if (!isRunning || isPaused || reducedMotion) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = withFrameMillis { it }
            while (true) {
                val frame = withFrameMillis { it }
                pulseMsState.longValue += (frame - last).coerceIn(0L, 100L)
                last = frame
            }
        }
    }

    val mandalaPath = remember { Path() }
    val wavePath = remember { Path() }
    val leftPath = remember { Path() }
    val rightPath = remember { Path() }
    val mixPath = remember { Path() }

    val waveAccent by animateColorAsState(
        targetValue = when (selectedFrequency.category) {
            ThirdEyeFrequencyCategory.SILENCE -> SoftIndigoCore
            ThirdEyeFrequencyCategory.PURE_TONE -> MoonLavender
            ThirdEyeFrequencyCategory.BINAURAL -> LucidCyan
            ThirdEyeFrequencyCategory.INSTRUMENT_SYNTH -> StarlightGold
        },
        animationSpec = OniriaMotion.finiteSpec(reducedMotion = reducedMotion, normalMillis = 360),
        label = "third_eye_wave_accent"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(168.dp)
                .testTag("third_eye_indigo_visual"),
            contentAlignment = Alignment.Center
        ) {
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val baseRadius = size.minDimension * 0.43f
                        val haloRadius = (baseRadius * 1.18f).coerceAtLeast(1f)
                        val haloBrush = Brush.radialGradient(
                            colors = listOf(
                                SoftIndigoCore.copy(alpha = 0.42f),
                                DeepIndigoGlow.copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = haloRadius
                        )
                        val ringStroke = Stroke(width = 1.5.dp.toPx())
                        val mixStroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                        val toneStroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        val binauralStroke = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round)

                        onDrawBehind {
                            val tSec = if (reducedMotion || !isRunning) 0f else pulseMsState.longValue / 1000f
                            val breath = if (reducedMotion || !isRunning) {
                                0.55f
                            } else {
                                0.5f + 0.5f * sin((tSec / 6.5f) * 2f * PI.toFloat())
                            }
                            val r = baseRadius * (0.78f + 0.14f * breath)

                            // Soft indigo halo (cached brush)
                            drawCircle(
                                brush = haloBrush,
                                radius = haloRadius,
                                center = center
                            )

                            // Harmonic resonance rings when frequency is active
                            if (selectedFrequency.category != ThirdEyeFrequencyCategory.SILENCE) {
                                val pulseRate = if (selectedFrequency == ThirdEyeFrequency.SHAMANIC_DRUM_4HZ) 1.0f else 0.28f
                                val pulseScale = if (reducedMotion || !isRunning) 0.5f else (tSec * pulseRate) % 1f
                                val ringRadius = baseRadius * (0.48f + 0.52f * pulseScale)
                                val ringAlpha = (1f - pulseScale) * if (isRunning) 0.34f else 0.20f
                                drawCircle(
                                    color = waveAccent.copy(alpha = ringAlpha),
                                    radius = ringRadius,
                                    center = center,
                                    style = ringStroke
                                )

                                // Subtle cymatic mandala contour around core
                                val lobeCount = when (selectedFrequency) {
                                    ThirdEyeFrequency.SILENCE -> 0
                                    ThirdEyeFrequency.TONE_111,
                                    ThirdEyeFrequency.TONE_OM_136_1,
                                    ThirdEyeFrequency.OM_DRONE -> 3
                                    ThirdEyeFrequency.TONE_MOON_210_42,
                                    ThirdEyeFrequency.TONE_432,
                                    ThirdEyeFrequency.SHAMANIC_DRUM_4HZ -> 4
                                    ThirdEyeFrequency.TONE_VENUS_221_23,
                                    ThirdEyeFrequency.TONE_528,
                                    ThirdEyeFrequency.CRYSTAL_BOWL -> 5
                                    ThirdEyeFrequency.TONE_852,
                                    ThirdEyeFrequency.BINAURAL_THETA_6,
                                    ThirdEyeFrequency.TIBETAN_BOWLS -> 6
                                    ThirdEyeFrequency.TONE_936,
                                    ThirdEyeFrequency.BINAURAL_SCHUMANN_7_83,
                                    ThirdEyeFrequency.WIND_CHIMES -> 7
                                    ThirdEyeFrequency.TONE_963,
                                    ThirdEyeFrequency.SOFT_GONG -> 8
                                    ThirdEyeFrequency.BINAURAL_DELTA_2 -> 2
                                    ThirdEyeFrequency.BINAURAL_ALPHA_10 -> 10
                                    ThirdEyeFrequency.HARMONIC_BOWL,
                                    ThirdEyeFrequency.ETHEREAL_ATMOSPHERE -> 6
                                }
                                if (lobeCount > 0) {
                                    mandalaPath.rewind()
                                    val points = 96
                                    val lobeDepth = if (isRunning) 0.085f else 0.055f
                                    val rot = if (reducedMotion || !isRunning) 0f else tSec * 0.35f
                                    for (i in 0..points) {
                                        val angle = (i.toFloat() / points.toFloat()) * (2f * PI.toFloat())
                                        val mod = 1f + lobeDepth * sin(angle * lobeCount + rot)
                                        val rad = r * 0.72f * mod
                                        val px = center.x + rad * cos(angle)
                                        val py = center.y + rad * sin(angle)
                                        if (i == 0) mandalaPath.moveTo(px, py) else mandalaPath.lineTo(px, py)
                                    }
                                    mandalaPath.close()
                                    drawPath(
                                        path = mandalaPath,
                                        color = waveAccent.copy(alpha = 0.32f),
                                        style = ringStroke
                                    )
                                }
                            }

                            // Core indigo layers
                            drawCircle(
                                color = SoftIndigoCore.copy(alpha = 0.30f),
                                radius = r * 0.56f,
                                center = center
                            )
                            drawCircle(
                                color = MoonLavender.copy(alpha = 0.52f),
                                radius = r * 0.22f,
                                center = center
                            )

                            // Animated frequency waveforms across the center band
                            val waveWidth = size.width * 0.84f
                            val leftX = (size.width - waveWidth) / 2f
                            val samples = 64
                            val amp = baseRadius * (if (isRunning) 0.16f else 0.11f)

                            when (selectedFrequency.category) {
                                ThirdEyeFrequencyCategory.SILENCE -> {
                                    if (selectedBackdropMix != ThirdEyeBackdropMix.NONE) {
                                        mixPath.rewind()
                                        val mixPhase = if (reducedMotion || !isRunning) 0f else tSec * 1.4f
                                        for (i in 0..samples) {
                                            val u = i.toFloat() / samples.toFloat()
                                            val env = sin(u * PI.toFloat())
                                            val y = center.y + sin(u * 2.5f * PI.toFloat() - mixPhase) * (amp * 0.55f) * env
                                            val x = leftX + u * waveWidth
                                            if (i == 0) mixPath.moveTo(x, y) else mixPath.lineTo(x, y)
                                        }
                                        drawPath(
                                            path = mixPath,
                                            color = LucidCyan.copy(alpha = 0.45f),
                                            style = mixStroke
                                        )
                                    }
                                }
                                ThirdEyeFrequencyCategory.PURE_TONE -> {
                                    val cycles = when {
                                        selectedFrequency.baseHz < 160.0 -> 2.0f
                                        selectedFrequency.baseHz < 300.0 -> 2.5f
                                        selectedFrequency.baseHz < 600.0 -> 3.0f
                                        else -> 4.5f
                                    }
                                    wavePath.rewind()
                                    val phaseShift = if (reducedMotion || !isRunning) 0f else tSec * 2.4f
                                    for (i in 0..samples) {
                                        val u = i.toFloat() / samples.toFloat()
                                        val envelope = sin(u * PI.toFloat())
                                        val y = center.y + sin(u * cycles * 2f * PI.toFloat() - phaseShift) * amp * envelope
                                        val x = leftX + u * waveWidth
                                        if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                                    }
                                    drawPath(
                                        path = wavePath,
                                        color = MoonLavender.copy(alpha = 0.85f),
                                        style = toneStroke
                                    )
                                }
                                ThirdEyeFrequencyCategory.BINAURAL -> {
                                    val beatVisualSpeed = when (selectedFrequency) {
                                        ThirdEyeFrequency.BINAURAL_DELTA_2 -> 1.1f
                                        ThirdEyeFrequency.BINAURAL_THETA_6 -> 2.1f
                                        ThirdEyeFrequency.BINAURAL_SCHUMANN_7_83 -> 2.6f
                                        ThirdEyeFrequency.BINAURAL_ALPHA_10 -> 3.1f
                                        else -> 2.0f
                                    }
                                    leftPath.rewind()
                                    rightPath.rewind()
                                    val basePhase = if (reducedMotion || !isRunning) 0f else tSec * 2.2f
                                    val rightOffset = if (reducedMotion || !isRunning) 0.9f else tSec * beatVisualSpeed * 0.9f + 0.9f

                                    for (i in 0..samples) {
                                        val u = i.toFloat() / samples.toFloat()
                                        val env = sin(u * PI.toFloat())
                                        val x = leftX + u * waveWidth
                                        val yL = center.y + sin(u * 3f * 2f * PI.toFloat() - basePhase) * amp * env
                                        val yR = center.y + sin(u * 3f * 2f * PI.toFloat() - basePhase - rightOffset) * (amp * 0.85f) * env
                                        if (i == 0) {
                                            leftPath.moveTo(x, yL)
                                            rightPath.moveTo(x, yR)
                                        } else {
                                            leftPath.lineTo(x, yL)
                                            rightPath.lineTo(x, yR)
                                        }
                                    }
                                    drawPath(
                                        path = leftPath,
                                        color = MoonLavender.copy(alpha = 0.82f),
                                        style = binauralStroke
                                    )
                                    drawPath(
                                        path = rightPath,
                                        color = LucidCyan.copy(alpha = 0.82f),
                                        style = binauralStroke
                                    )
                                }
                                ThirdEyeFrequencyCategory.INSTRUMENT_SYNTH -> {
                                    wavePath.rewind()
                                    val phaseShift = if (reducedMotion || !isRunning) 0f else tSec * 1.9f
                                    val baseCycles = if (selectedFrequency == ThirdEyeFrequency.SHAMANIC_DRUM_4HZ) 4.0f else 2.5f
                                    for (i in 0..samples) {
                                        val u = i.toFloat() / samples.toFloat()
                                        val env = sin(u * PI.toFloat())
                                        val harmonic = 0.68f * sin(u * baseCycles * 2f * PI.toFloat() - phaseShift) +
                                            0.32f * sin(u * (baseCycles * 2f) * PI.toFloat() - phaseShift * 1.5f)
                                        val y = center.y + harmonic * amp * env
                                        val x = leftX + u * waveWidth
                                        if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                                    }
                                    drawPath(
                                        path = wavePath,
                                        color = StarlightGold.copy(alpha = 0.85f),
                                        style = toneStroke
                                    )
                                }
                            }
                        }
                    }
            )
        }

        AnimatedContent(
            targetState = selectedFrequency,
            transitionSpec = {
                if (reducedMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    fadeIn(tween(220, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(160, easing = FastOutSlowInEasing))
                }
            },
            label = "third_eye_freq_caption"
        ) { freq ->
            val caption = when (freq.category) {
                ThirdEyeFrequencyCategory.SILENCE -> if (selectedBackdropMix == ThirdEyeBackdropMix.NONE) {
                    "Visualización índigo en silencio"
                } else {
                    "Visualización índigo · ${selectedBackdropMix.labelEs}"
                }
                ThirdEyeFrequencyCategory.PURE_TONE -> "Onda armónica · ${freq.shortChipEs}"
                ThirdEyeFrequencyCategory.BINAURAL -> {
                    val rightHz = freq.baseHz + freq.beatHz
                    val rightFormatted = if (rightHz % 1.0 == 0.0) {
                        "${rightHz.roundToInt()} Hz"
                    } else {
                        String.format(java.util.Locale("es", "ES"), "%.2f Hz", rightHz)
                    }
                    "Estéreo 200 Hz ↔ $rightFormatted (${freq.shortChipEs})"
                }
                ThirdEyeFrequencyCategory.INSTRUMENT_SYNTH ->
                    "Instrumento sintetizado · ${freq.shortChipEs}"
            }
            Text(
                text = caption,
                style = MaterialTheme.typography.labelMedium,
                color = waveAccent,
                modifier = Modifier.testTag("third_eye_visual_caption")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThirdEyeAudioConfigSection(
    selectedFrequency: ThirdEyeFrequency,
    selectedBackdropMix: ThirdEyeBackdropMix,
    volume: Float,
    onFrequencySelect: (ThirdEyeFrequency) -> Unit,
    onBackdropMixSelect: (ThirdEyeBackdropMix) -> Unit,
    onVolumeChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    activeMode: MeditationMode = MeditationMode.THIRD_EYE
) {
    val reducedMotion = LocalReducedMotion.current
    val suggestedGroup = when (activeMode) {
        MeditationMode.THIRD_EYE -> MeditationSoundGroup.THIRD_EYE
        MeditationMode.SLEEP_VISUALIZATION -> MeditationSoundGroup.VISUALIZATION
        MeditationMode.BODY_SCAN -> MeditationSoundGroup.DEEP_MEDITATION
        MeditationMode.BREATHING_4_6, MeditationMode.BREATHING_BOX -> MeditationSoundGroup.NONE
    }

    val categorizedGroups = remember {
        listOf(
            MeditationSoundGroup.THIRD_EYE,
            MeditationSoundGroup.DEEP_MEDITATION,
            MeditationSoundGroup.VISUALIZATION
        ).map { group ->
            group to ThirdEyeFrequency.entries.filter { it.soundGroup == group }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("meditation_sound_studio"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.GraphicEq,
                contentDescription = null,
                tint = LucidCyan,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Biblioteca sonora generada en la app",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // Base silenciosa (Sin tono)
        FilterChip(
            selected = selectedFrequency == ThirdEyeFrequency.SILENCE,
            onClick = { onFrequencySelect(ThirdEyeFrequency.SILENCE) },
            label = {
                Text(
                    text = ThirdEyeFrequency.SILENCE.labelEs,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
            ),
            modifier = Modifier.testTag("third_eye_freq_${ThirdEyeFrequency.SILENCE.name.lowercase()}")
        )

        // Categorized sounds without duplicates or omissions
        categorizedGroups.forEach { (group, items) ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sound_category_${group.name.lowercase()}"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = group.titleEs,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (group == suggestedGroup) LucidCyan else MaterialTheme.colorScheme.onSurface
                    )
                    if (group == suggestedGroup) {
                        Surface(
                            color = LucidCyan.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, LucidCyan.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "Sugerido",
                                style = MaterialTheme.typography.labelSmall,
                                color = LucidCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = group.subtitleEs,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items.forEach { freq ->
                        val isBinaural = freq.category == ThirdEyeFrequencyCategory.BINAURAL
                        val isInstrument = freq.category == ThirdEyeFrequencyCategory.INSTRUMENT_SYNTH
                        FilterChip(
                            selected = selectedFrequency == freq,
                            onClick = { onFrequencySelect(freq) },
                            leadingIcon = if (isBinaural) {
                                {
                                    Icon(
                                        imageVector = Icons.Outlined.Headphones,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            } else null,
                            label = {
                                Text(
                                    text = freq.shortChipEs,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = when {
                                    isBinaural -> MaterialTheme.colorScheme.tertiaryContainer
                                    isInstrument -> MaterialTheme.colorScheme.secondaryContainer
                                    else -> MaterialTheme.colorScheme.primaryContainer
                                },
                                selectedLabelColor = when {
                                    isBinaural -> MaterialTheme.colorScheme.onTertiaryContainer
                                    isInstrument -> MaterialTheme.colorScheme.onSecondaryContainer
                                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            ),
                            modifier = Modifier.testTag("third_eye_freq_${freq.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // Headphone requirement notice for binaurals (2, 6, 7.83 and 10 Hz over 200 Hz carrier)
        Surface(
            color = if (selectedFrequency.requiresHeadphones) {
                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(
                1.dp,
                if (selectedFrequency.requiresHeadphones) {
                    LucidCyan.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Headphones,
                    contentDescription = null,
                    tint = LucidCyan,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Los binaurales (Delta 2, Theta 6, Schumann 7,83 y Alfa 10 Hz) envían un tono distinto a cada oído sobre 200 Hz y requieren audífonos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("third_eye_headphone_notice")
                )
            }
        }

        // Ficha informativa: Qué es / Se usa para / Evidencia
        AnimatedContent(
            targetState = selectedFrequency,
            transitionSpec = {
                if (reducedMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    fadeIn(tween(220, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(150, easing = FastOutSlowInEasing))
                }
            },
            label = "third_eye_tradition_note"
        ) { freq ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MoonLavender.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("meditation_sound_info_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = freq.labelEs,
                            style = MaterialTheme.typography.titleSmall,
                            color = MoonLavender,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            color = MoonLavender.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = freq.soundGroup.titleEs,
                                style = MaterialTheme.typography.labelSmall,
                                color = MoonLavender,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    SoundInfoBlock(
                        heading = "Qué es",
                        body = freq.whatIsEs,
                        accent = LucidCyan,
                        modifier = Modifier.testTag("sound_info_what_is")
                    )
                    SoundInfoBlock(
                        heading = "Se usa para",
                        body = freq.usedForEs,
                        accent = StarlightGold,
                        modifier = Modifier.testTag("sound_info_used_for")
                    )
                    SoundInfoBlock(
                        heading = "Evidencia",
                        body = freq.evidenceEs,
                        accent = SyncedEmerald,
                        modifier = Modifier.testTag("sound_info_evidence")
                    )

                    Text(
                        text = "Las asociaciones se describen según la tradición y sin evidencia sólida; no prometen efectos médicos ni resultados garantizados.",
                        style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Backdrop mix with generated rain or ocean waves
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.GraphicEq,
                contentDescription = null,
                tint = MoonLavender,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Mezclador opcional con lluvia u olas",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ThirdEyeBackdropMix.entries.forEach { mix ->
                FilterChip(
                    selected = selectedBackdropMix == mix,
                    onClick = { onBackdropMixSelect(mix) },
                    label = {
                        Text(
                            text = mix.labelEs,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier.testTag("third_eye_mix_${mix.name.lowercase()}")
                )
            }
        }

        // Low initial volume slider with fade-in/fade-out note
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                        imageVector = Icons.Outlined.VolumeDown,
                        contentDescription = null,
                        tint = StarlightGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Volumen suave (fundido entrada/salida)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "${(volume * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = StarlightGold,
                    modifier = Modifier.testTag("third_eye_volume_text")
                )
            }
            Slider(
                value = volume,
                onValueChange = onVolumeChange,
                valueRange = 0.05f..0.75f,
                colors = SliderDefaults.colors(
                    thumbColor = StarlightGold,
                    activeTrackColor = StarlightGold
                ),
                modifier = Modifier.testTag("third_eye_volume_slider")
            )
        }

        // Safety warning card
        Surface(
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.32f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("third_eye_safety_notice"),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Aviso: No usar conduciendo ni operando maquinaria. Si tienes epilepsia, consulta antes con un médico. Detente si sientes mareo o malestar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun SoundInfoBlock(
    heading: String,
    body: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = heading,
            style = MaterialTheme.typography.labelMedium,
            color = accent
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

