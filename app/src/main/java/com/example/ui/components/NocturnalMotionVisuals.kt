package com.example.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.StarlightGold
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private data class StarSpec(
    val xFraction: Float,
    val yFraction: Float,
    val radiusDp: Float,
    val baseAlpha: Float,
    val phaseOffset: Float,
    val speedRadPerSec: Float,
    val colorIndex: Int,
    val isSparkle: Boolean
)

private val DefaultStarSpecs: List<StarSpec> by lazy {
    val rng = Random(20261215)
    List(42) { idx ->
        StarSpec(
            xFraction = rng.nextFloat(),
            yFraction = rng.nextFloat(),
            radiusDp = 0.85f + rng.nextFloat() * 1.35f,
            baseAlpha = 0.14f + rng.nextFloat() * 0.24f,
            phaseOffset = rng.nextFloat() * (2f * PI.toFloat()),
            speedRadPerSec = 0.35f + rng.nextFloat() * 0.65f,
            colorIndex = idx % 4,
            isSparkle = idx % 11 == 0
        )
    }
}

/**
 * Subtle nocturnal starfield backdrop.
 * Gently twinkles in standard mode and remains calm and static when system Reduced Motion is active.
 * Pauses frame ticks automatically when the Lifecycle drops below STARTED and avoids per-frame recompositions.
 */
@Composable
fun SubtleStarfieldBackground(
    modifier: Modifier = Modifier,
    alphaMultiplier: Float = 1f,
    nebulaAccent: Color = MoonLavender
) {
    val reducedMotion = LocalReducedMotion.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val stars = remember { DefaultStarSpecs }
    val elapsedMsState = remember { mutableLongStateOf(0L) }

    LaunchedEffect(reducedMotion, lifecycleOwner, alphaMultiplier) {
        if (reducedMotion || alphaMultiplier <= 0f) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = withFrameMillis { it }
            while (true) {
                val now = withFrameMillis { it }
                val delta = now - last
                if (delta >= 50L) {
                    elapsedMsState.longValue += delta.coerceIn(0L, 150L)
                    last = now
                }
            }
        }
    }

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .testTag("nocturnal_starfield_background")
            .drawWithCache {
                val nebulaCenter = Offset(size.width * 0.78f, size.height * 0.16f)
                val nebulaRadius = (size.maxDimension * 0.55f).coerceAtLeast(1f)
                val nebulaBrush = Brush.radialGradient(
                    colors = listOf(
                        nebulaAccent.copy(alpha = 0.08f * alphaMultiplier),
                        Color.Transparent
                    ),
                    center = nebulaCenter,
                    radius = nebulaRadius
                )
                val driftAmplitudePx = if (reducedMotion) 0f else 3.5.dp.toPx()
                val lineStrokePx = 0.9.dp.toPx()

                onDrawBehind {
                    val tSec = if (reducedMotion) 0f else elapsedMsState.longValue / 1000f

                    drawCircle(
                        brush = nebulaBrush,
                        radius = nebulaRadius,
                        center = nebulaCenter
                    )

                    stars.forEach { star ->
                        val twinkle = if (reducedMotion) {
                            1f
                        } else {
                            0.58f + 0.42f * sin(star.phaseOffset + tSec * star.speedRadPerSec)
                        }
                        val driftY = if (reducedMotion) {
                            0f
                        } else {
                            sin(star.phaseOffset + tSec * 0.18f) * driftAmplitudePx
                        }
                        val center = Offset(
                            x = star.xFraction * size.width,
                            y = star.yFraction * size.height + driftY
                        )
                        val color = when (star.colorIndex) {
                            0 -> InkPrimary
                            1 -> MoonLavender
                            2 -> StarlightGold
                            else -> LucidCyan
                        }
                        val alpha = (star.baseAlpha * twinkle * alphaMultiplier).coerceIn(0f, 0.65f)
                        val r = star.radiusDp.dp.toPx()

                        drawCircle(
                            color = color.copy(alpha = alpha),
                            radius = r,
                            center = center
                        )

                        if (star.isSparkle) {
                            val arm = r * 2.7f
                            drawLine(
                                color = color.copy(alpha = alpha * 0.7f),
                                start = Offset(center.x - arm, center.y),
                                end = Offset(center.x + arm, center.y),
                                strokeWidth = lineStrokePx
                            )
                            drawLine(
                                color = color.copy(alpha = alpha * 0.7f),
                                start = Offset(center.x, center.y - arm),
                                end = Offset(center.x, center.y + arm),
                                strokeWidth = lineStrokePx
                            )
                        }
                    }
                }
            }
    )
}
