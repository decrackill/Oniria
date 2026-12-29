package com.example.ui.meditation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.domain.model.BreathingPhaseKind
import com.example.domain.model.MeditationContent
import com.example.domain.model.MeditationMode
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.NormalIndigo
import com.example.ui.theme.OniriaMotion
import com.example.ui.theme.StarlightGold
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Builds a closed clockwise rounded-square [Path] starting at the exact diagonal midpoint
 * (-135°) of the top-left rounded corner so each 25% of [PathMeasure.length] maps cleanly to
 * one side (top, right, bottom, left) from corner midpoint to corner midpoint.
 */
internal fun buildRoundedSquareBoxPath(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    cornerRadiusPx: Float
): Path {
    val side = min(right - left, bottom - top).coerceAtLeast(1f)
    val r = cornerRadiusPx.coerceIn(0f, side * 0.45f)
    return Path().apply {
        if (r <= 0.5f) {
            moveTo(left, top)
            lineTo(right, top)
            lineTo(right, bottom)
            lineTo(left, bottom)
            close()
            return@apply
        }
        val d = 2f * r
        val rectTopLeft = Rect(left, top, left + d, top + d)
        val rectTopRight = Rect(right - d, top, right, top + d)
        val rectBottomRight = Rect(right - d, bottom - d, right, bottom)
        val rectBottomLeft = Rect(left, bottom - d, left + d, bottom)

        // Start at top-left corner midpoint (-135°) -> top tangent (-90°)
        arcTo(rectTopLeft, startAngleDegrees = -135f, sweepAngleDegrees = 45f, forceMoveTo = true)
        lineTo(right - r, top)
        // Top-right rounded corner (-90° -> 0°), midpoint (-45°) hits at 25% length
        arcTo(rectTopRight, startAngleDegrees = -90f, sweepAngleDegrees = 90f, forceMoveTo = false)
        lineTo(right, bottom - r)
        // Bottom-right rounded corner (0° -> 90°), midpoint (+45°) hits at 50% length
        arcTo(rectBottomRight, startAngleDegrees = 0f, sweepAngleDegrees = 90f, forceMoveTo = false)
        lineTo(left + r, bottom)
        // Bottom-left rounded corner (90° -> 180°), midpoint (+135°) hits at 75% length
        arcTo(rectBottomLeft, startAngleDegrees = 90f, sweepAngleDegrees = 90f, forceMoveTo = false)
        lineTo(left, top + r)
        // Finish remaining half of top-left rounded corner (180° -> 225° / -135°)
        arcTo(rectTopLeft, startAngleDegrees = 180f, sweepAngleDegrees = 45f, forceMoveTo = false)
        close()
    }
}

@Composable
fun AnimatedBreathingVisual(
    mode: MeditationMode,
    isRunning: Boolean,
    isPaused: Boolean,
    serviceElapsedMillis: Long,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestServiceElapsedState = rememberUpdatedState(serviceElapsedMillis)

    // Single source of truth: anchored strictly to MeditationService's elapsedMillis,
    // keyed only on (mode, isRunning) so recompositions never restart or reset the cycle.
    val smoothSessionElapsedState = remember(mode, isRunning) {
        mutableLongStateOf(if (isRunning) serviceElapsedMillis else 0L)
    }

    LaunchedEffect(mode, isRunning, isPaused, reducedMotion, lifecycleOwner) {
        if (!isRunning || isPaused || reducedMotion) {
            smoothSessionElapsedState.longValue = if (isRunning) latestServiceElapsedState.value else 0L
            return@LaunchedEffect
        }

        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var anchorServiceElapsed = latestServiceElapsedState.value
            var anchorFrameMs = withFrameMillis { it }
            smoothSessionElapsedState.longValue = anchorServiceElapsed

            while (true) {
                val frameMs = withFrameMillis { it }
                val authoritative = latestServiceElapsedState.value
                if (authoritative != anchorServiceElapsed) {
                    val predicted = anchorServiceElapsed + (frameMs - anchorFrameMs).coerceAtLeast(0L)
                    anchorServiceElapsed = authoritative
                    anchorFrameMs = if (abs(authoritative - predicted) <= 250L) {
                        frameMs - (predicted - authoritative).coerceIn(0L, 120L)
                    } else {
                        frameMs
                    }
                }
                val frameOffset = (frameMs - anchorFrameMs).coerceIn(0L, 180L)
                smoothSessionElapsedState.longValue = anchorServiceElapsed + frameOffset
            }
        }
    }

    // Discrete UI state (phase label & integer seconds) only changes ~1x/sec, avoiding 60-120Hz text recompositions
    val discreteState by remember(mode, isRunning, isPaused, reducedMotion) {
        derivedStateOf {
            val latestServiceElapsed = latestServiceElapsedState.value
            val smooth = smoothSessionElapsedState.longValue
            val effective = when {
                !isRunning -> 0L
                isPaused || reducedMotion -> latestServiceElapsed
                abs(latestServiceElapsed - smooth) > 300L -> latestServiceElapsed
                else -> smooth
            }
            val snap = MeditationContent.breathingSnapshotAt(mode, effective)
            Triple(snap.phase, snap.secondsRemainingInPhase, snap.phaseIndex)
        }
    }
    val discretePhase = discreteState.first
    val secondsRemaining = discreteState.second

    val reducedTargetScale = when (discretePhase.kind) {
        BreathingPhaseKind.INHALE, BreathingPhaseKind.HOLD_FULL -> 0.92f
        BreathingPhaseKind.EXHALE -> 0.42f
        BreathingPhaseKind.HOLD_EMPTY -> 0.38f
    }
    val reducedAnimatedScale by animateFloatAsState(
        targetValue = reducedTargetScale,
        animationSpec = OniriaMotion.finiteSpec(reducedMotion = true),
        label = "breathing_reduced_scale"
    )

    val targetAccentColor = when (discretePhase.kind) {
        BreathingPhaseKind.INHALE -> LucidCyan
        BreathingPhaseKind.HOLD_FULL -> StarlightGold
        BreathingPhaseKind.EXHALE -> MoonLavender
        BreathingPhaseKind.HOLD_EMPTY -> NormalIndigo
    }
    val accentColorState = animateColorAsState(
        targetValue = targetAccentColor,
        animationSpec = OniriaMotion.finiteSpec(reducedMotion = reducedMotion, normalMillis = 450),
        label = "breathing_accent_color"
    )

    val partialPath = remember { Path() }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(216.dp)
                .clipToBounds()
                .testTag("breathing_animation_canvas"),
            contentAlignment = Alignment.Center
        ) {
            key(mode) {
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val pad = size.minDimension * 0.08f
                            val roundedBoxPath = if (mode == MeditationMode.BREATHING_BOX) {
                                buildRoundedSquareBoxPath(
                                    left = pad,
                                    top = pad,
                                    right = size.width - pad,
                                    bottom = size.height - pad,
                                    cornerRadiusPx = 24.dp.toPx()
                                )
                            } else {
                                null
                            }
                            val pathMeasure = roundedBoxPath?.let { path ->
                                PathMeasure().apply { setPath(path, false) }
                            }
                            val totalLength = pathMeasure?.length ?: 0f
                            val cornerPositions = pathMeasure?.let { pm ->
                                Array(4) { idx -> pm.getPosition(totalLength * (idx / 4f)) }
                            }

                            val boxTrackStroke = Stroke(width = 3.dp.toPx())
                            val boxActiveStroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                            val thinStroke = Stroke(width = 1.5.dp.toPx())
                            val secondaryHaloStroke = Stroke(width = 1.8.dp.toPx())
                            val orbStroke = Stroke(width = 2.5.dp.toPx())
                            val cornerDotRadius = 3.dp.toPx()
                            val markerOuterRadius = 10.dp.toPx()
                            val markerInnerRadius = 5.5.dp.toPx()
                            val outerRingRadius = size.minDimension * 0.44f
                            val maxOrbRadius = if (mode == MeditationMode.BREATHING_BOX) {
                                size.minDimension * 0.30f
                            } else {
                                size.minDimension * 0.34f
                            }

                            onDrawBehind {
                                val latestServiceElapsed = latestServiceElapsedState.value
                                val smooth = smoothSessionElapsedState.longValue
                                val effectiveElapsed = when {
                                    !isRunning -> 0L
                                    isPaused || reducedMotion -> latestServiceElapsed
                                    abs(latestServiceElapsed - smooth) > 300L -> latestServiceElapsed
                                    else -> smooth
                                }
                                val snapshot = MeditationContent.breathingSnapshotAt(mode, effectiveElapsed)
                                val phase = snapshot.phase
                                val accentColor = accentColorState.value

                                val smoothT = if (reducedMotion) {
                                    if (phase.kind == BreathingPhaseKind.INHALE || phase.kind == BreathingPhaseKind.HOLD_FULL) 1f else 0f
                                } else {
                                    (0.5f - 0.5f * cos(snapshot.phaseProgress * PI.toFloat())).coerceIn(0f, 1f)
                                }

                                val scaleFactor = if (reducedMotion) {
                                    reducedAnimatedScale
                                } else {
                                    when (phase.kind) {
                                        BreathingPhaseKind.INHALE -> 0.38f + 0.56f * smoothT
                                        BreathingPhaseKind.HOLD_FULL -> 0.94f
                                        BreathingPhaseKind.EXHALE -> 0.94f - 0.56f * smoothT
                                        BreathingPhaseKind.HOLD_EMPTY -> 0.38f
                                    }
                                }

                                val haloBreathSwell = if (reducedMotion) {
                                    0f
                                } else {
                                    when (phase.kind) {
                                        BreathingPhaseKind.INHALE -> smoothT
                                        BreathingPhaseKind.HOLD_FULL -> 0.90f + 0.10f * sin(snapshot.phaseProgress * 2f * PI.toFloat())
                                        BreathingPhaseKind.EXHALE -> 1f - smoothT
                                        BreathingPhaseKind.HOLD_EMPTY -> 0.08f
                                    }
                                }

                                if (mode == MeditationMode.BREATHING_BOX &&
                                    roundedBoxPath != null &&
                                    pathMeasure != null &&
                                    cornerPositions != null
                                ) {
                                    drawPath(
                                        path = roundedBoxPath,
                                        color = accentColor.copy(alpha = 0.20f),
                                        style = boxTrackStroke
                                    )

                                    val totalPhases = snapshot.totalPhases.coerceAtLeast(1)
                                    val overallFraction = ((snapshot.phaseIndex + snapshot.phaseProgress) / totalPhases.toFloat())
                                        .coerceIn(0f, 1f)
                                    val currentDistance = (totalLength * overallFraction).coerceIn(0f, totalLength)

                                    for (cornerPos in cornerPositions) {
                                        drawCircle(
                                            color = accentColor.copy(alpha = 0.35f),
                                            radius = cornerDotRadius,
                                            center = cornerPos
                                        )
                                    }

                                    if (currentDistance > 0.5f) {
                                        partialPath.rewind()
                                        pathMeasure.getSegment(0f, currentDistance, partialPath, true)
                                        drawPath(
                                            path = partialPath,
                                            color = accentColor,
                                            style = boxActiveStroke
                                        )
                                    }

                                    val marker = pathMeasure.getPosition(currentDistance)
                                    drawCircle(
                                        color = accentColor.copy(alpha = 0.32f),
                                        radius = markerOuterRadius,
                                        center = marker
                                    )
                                    drawCircle(
                                        color = accentColor,
                                        radius = markerInnerRadius,
                                        center = marker
                                    )
                                } else {
                                    drawCircle(
                                        color = accentColor.copy(alpha = 0.14f),
                                        radius = outerRingRadius,
                                        center = center,
                                        style = thinStroke
                                    )
                                    drawCircle(
                                        color = accentColor.copy(alpha = 0.24f),
                                        radius = outerRingRadius * (0.64f + 0.18f * scaleFactor),
                                        center = center,
                                        style = thinStroke
                                    )
                                }

                                val orbRadius = maxOrbRadius * scaleFactor
                                val outerHaloRadius = orbRadius * (1.22f + 0.12f * haloBreathSwell)
                                val secondaryHaloRadius = orbRadius * (1.09f + 0.06f * haloBreathSwell)

                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            accentColor.copy(alpha = 0.36f + 0.12f * haloBreathSwell),
                                            accentColor.copy(alpha = 0.14f + 0.06f * haloBreathSwell),
                                            Color.Transparent
                                        ),
                                        center = center,
                                        radius = outerHaloRadius.coerceAtLeast(1f)
                                    ),
                                    radius = outerHaloRadius,
                                    center = center
                                )

                                drawCircle(
                                    color = accentColor.copy(alpha = 0.20f + 0.10f * haloBreathSwell),
                                    radius = secondaryHaloRadius,
                                    center = center,
                                    style = secondaryHaloStroke
                                )

                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            accentColor.copy(alpha = 0.34f),
                                            accentColor.copy(alpha = 0.18f)
                                        ),
                                        center = center,
                                        radius = orbRadius.coerceAtLeast(1f)
                                    ),
                                    radius = orbRadius,
                                    center = center
                                )
                                drawCircle(
                                    color = accentColor.copy(alpha = 0.90f),
                                    radius = orbRadius,
                                    center = center,
                                    style = orbStroke
                                )
                            }
                        }
                )
            }
        }

        // Phase label & countdown positioned cleanly outside the breathing orb so nothing overlaps
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            AnimatedContent(
                targetState = discretePhase.label,
                transitionSpec = {
                    if (reducedMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        fadeIn(tween(220, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(180, easing = FastOutSlowInEasing))
                    }
                },
                label = "breathing_phase_label_anim"
            ) { labelText ->
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("breathing_phase_label")
                )
            }
            Text(
                text = "$secondsRemaining s",
                style = MaterialTheme.typography.headlineMedium,
                color = accentColorState.value,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("breathing_phase_seconds")
            )
            if (!isRunning) {
                Text(
                    text = if (mode == MeditationMode.BREATHING_BOX) "Ritmo 4-4-4-4" else "Ritmo 4-6",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun GuidedMeditationStepCard(
    mode: MeditationMode,
    stepIndex: Int,
    onPreviousStep: () -> Unit,
    onNextStep: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val steps = remember(mode) { MeditationContent.stepsFor(mode) }
    if (steps.isEmpty()) return

    val safeIndex = stepIndex.coerceIn(0, steps.lastIndex)
    val rawProgress = (safeIndex + 1).toFloat() / steps.size.toFloat()
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = OniriaMotion.finiteSpec(reducedMotion = reducedMotion, normalMillis = 420),
        label = "guided_step_progress"
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MoonLavender.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Paso ${safeIndex + 1} de ${steps.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = LucidCyan,
                    modifier = Modifier.testTag("guided_step_counter")
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onPreviousStep,
                        enabled = safeIndex > 0,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("guided_prev_step_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Paso anterior"
                        )
                    }
                    IconButton(
                        onClick = onNextStep,
                        enabled = safeIndex < steps.lastIndex,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("guided_next_step_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Siguiente paso"
                        )
                    }
                }
            }

            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp),
                color = MoonLavender,
                trackColor = MaterialTheme.colorScheme.outlineVariant
            )

            AnimatedContent(
                targetState = safeIndex,
                transitionSpec = {
                    if (reducedMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else if (targetState >= initialState) {
                        (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 6 })
                            .togetherWith(
                                fadeOut(tween(180)) +
                                    slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 6 }
                            )
                    } else {
                        (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { -it / 6 })
                            .togetherWith(
                                fadeOut(tween(180)) +
                                    slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 6 }
                            )
                    }
                },
                label = "guided_step_transition"
            ) { idx ->
                val step = steps[idx.coerceIn(0, steps.lastIndex)]
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = step.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = StarlightGold,
                        textAlign = TextAlign.Start
                    )
                    Text(
                        text = step.instruction,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}
