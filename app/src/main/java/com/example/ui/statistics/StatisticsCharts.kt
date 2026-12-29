package com.example.ui.statistics

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.DreamType
import com.example.domain.model.DreamTypeStatItem
import com.example.domain.model.HeatmapDayCell
import com.example.domain.model.SpanishStatsFormat
import com.example.domain.model.StatsSeriesOption
import com.example.domain.model.WeeklyEvolutionPoint
import com.example.ui.components.dreamTypeVisuals
import com.example.ui.components.parseHexColorOrDefault
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.NightmareCoral
import com.example.ui.theme.RecurrentViolet
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.SyncedEmerald
import kotlin.math.ceil

@Composable
internal fun rememberChartProgress(key: Any): Float {
    val reducedMotion = LocalReducedMotion.current
    var target by remember(key) { mutableFloatStateOf(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(key, reducedMotion) {
        target = 1f
    }
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = 680, easing = FastOutSlowInEasing)
        },
        label = "stats_chart_progress"
    )
    return animated
}

data class LineChartSeriesPoint(
    val label: String,
    val primaryValue: Float,
    val secondaryValue: Float
)

@Composable
fun DualLineEvolutionCard(
    title: String,
    subtitle: String,
    primaryLabel: String,
    secondaryLabel: String,
    primaryColor: Color,
    secondaryColor: Color,
    points: List<LineChartSeriesPoint>,
    fixedMaxY: Float? = null,
    testTagPrefix: String,
    icon: ImageVector = Icons.Outlined.ShowChart,
    helpText: String? = null
) {
    if (points.isEmpty()) return
    val progress = rememberChartProgress(points.size to testTagPrefix)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val maxY = (fixedMaxY ?: points.maxOf { maxOf(it.primaryValue, it.secondaryValue) })
        .coerceAtLeast(1f)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = primaryColor, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StatsLegendDot(color = primaryColor, label = primaryLabel)
                StatsLegendDot(color = secondaryColor, label = secondaryLabel)
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .testTag("${testTagPrefix}_canvas")
            ) {
                val padX = 12.dp.toPx()
                val padTop = 14.dp.toPx()
                val padBottom = 14.dp.toPx()
                val plotW = (size.width - padX * 2).coerceAtLeast(1f)
                val plotH = (size.height - padTop - padBottom).coerceAtLeast(1f)

                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                for (step in 0..2) {
                    val y = padTop + plotH * (step / 2f)
                    drawLine(
                        color = gridColor,
                        start = Offset(padX, y),
                        end = Offset(size.width - padX, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )
                }

                val stepX = if (points.size <= 1) 0f else plotW / (points.size - 1).toFloat()

                fun pointOffset(index: Int, value: Float): Offset {
                    val x = if (points.size <= 1) size.width / 2f else padX + stepX * index
                    val frac = (value / maxY).coerceIn(0f, 1f) * progress
                    val y = padTop + plotH * (1f - frac)
                    return Offset(x, y)
                }

                if (points.size >= 2) {
                    val primaryPath = Path()
                    val areaPath = Path()
                    val secondaryPath = Path()

                    points.forEachIndexed { idx, pt ->
                        val p1 = pointOffset(idx, pt.primaryValue)
                        val p2 = pointOffset(idx, pt.secondaryValue)
                        if (idx == 0) {
                            primaryPath.moveTo(p1.x, p1.y)
                            secondaryPath.moveTo(p2.x, p2.y)
                            areaPath.moveTo(p1.x, padTop + plotH)
                            areaPath.lineTo(p1.x, p1.y)
                        } else {
                            primaryPath.lineTo(p1.x, p1.y)
                            secondaryPath.lineTo(p2.x, p2.y)
                            areaPath.lineTo(p1.x, p1.y)
                        }
                    }
                    val lastX = pointOffset(points.lastIndex, points.last().primaryValue).x
                    areaPath.lineTo(lastX, padTop + plotH)
                    areaPath.close()

                    drawPath(
                        path = areaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(primaryColor.copy(alpha = 0.24f), Color.Transparent),
                            startY = padTop,
                            endY = padTop + plotH
                        )
                    )
                    drawPath(
                        path = primaryPath,
                        color = primaryColor,
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = secondaryPath,
                        color = secondaryColor,
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                points.forEachIndexed { idx, pt ->
                    val p1 = pointOffset(idx, pt.primaryValue)
                    val p2 = pointOffset(idx, pt.secondaryValue)
                    drawCircle(color = primaryColor, radius = 4.dp.toPx(), center = p1)
                    drawCircle(color = secondaryColor, radius = 3.5.dp.toPx(), center = p2)
                }
            }

            if (points.isNotEmpty()) {
                val labelsToShow = if (points.size <= 5) {
                    points
                } else {
                    listOf(points.first(), points[points.size / 2], points.last())
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    labelsToShow.forEach { pt ->
                        Text(
                            text = pt.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (!helpText.isNullOrBlank()) {
                ChartHelpCaption(text = helpText)
            }
        }
    }
}

@Composable
fun WeeklyQualityClarityCard(points: List<WeeklyEvolutionPoint>) {
    if (points.isEmpty()) return
    DualLineEvolutionCard(
        title = "Calidad y claridad por semana",
        subtitle = "Promedio semanal en escala de 1 a 5",
        primaryLabel = "Calidad",
        secondaryLabel = "Claridad",
        primaryColor = SyncedEmerald,
        secondaryColor = StarlightGold,
        points = points.map {
            LineChartSeriesPoint(
                label = it.shortLabelEs,
                primaryValue = it.averageQuality,
                secondaryValue = it.averageClarity
            )
        },
        fixedMaxY = 5f,
        testTagPrefix = "stats_weekly_quality_clarity",
        icon = Icons.Outlined.Timeline
    )
}

@Composable
fun DreamTypeDonutCard(
    items: List<DreamTypeStatItem>,
    totalDreams: Int,
    onTypeClick: (DreamType) -> Unit,
    onCustomTypeClick: (String) -> Unit = {},
    helpText: String = "Cómo leerla: cada arco muestra la proporción de ese tipo (incluye los 16 integrados y tus tipos propios). La suma siempre coincide con el total."
) {
    if (items.isEmpty()) return
    val progress = rememberChartProgress(items.size to totalDreams)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_type_donut_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DonutLarge,
                    contentDescription = null,
                    tint = RecurrentViolet,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text("Distribución por tipo", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Toca un tipo para ver esos sueños",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    modifier = Modifier.size(132.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    Canvas(
                        modifier = Modifier
                            .size(132.dp)
                            .testTag("stats_type_donut_canvas")
                    ) {
                        val strokeWidth = 18.dp.toPx()
                        val diameter = size.minDimension - strokeWidth
                        val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                        val arcSize = Size(diameter, diameter)

                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth)
                        )

                        var startAngle = -90f
                        val sum = items.sumOf { it.count }.coerceAtLeast(1).toFloat()
                        items.forEach { item ->
                            val sweep = (item.count / sum) * 360f * progress
                            if (sweep > 0.5f) {
                                drawArc(
                                    color = dreamTypeStatColor(item),
                                    startAngle = startAngle,
                                    sweepAngle = (sweep - 2f).coerceAtLeast(0.5f),
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                )
                            }
                            startAngle += sweep
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = SpanishStatsFormat.formatInt(totalDreams),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "sueños",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items.forEach { item ->
                        val color = dreamTypeStatColor(item)
                        val rowTagSuffix = item.key.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val custom = item.customTypeName
                                    if (!custom.isNullOrBlank()) {
                                        onCustomTypeClick(custom)
                                    } else {
                                        onTypeClick(item.type)
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("stats_type_row_$rowTagSuffix"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(color)
                            )
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${SpanishStatsFormat.formatInt(item.count)} · ${SpanishStatsFormat.formatPercent(item.percentage)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (helpText.isNotBlank()) {
                ChartHelpCaption(text = helpText)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DreamHeatmapCalendarCard(
    cells: List<HeatmapDayCell>,
    helpText: String = "Cómo leerla: cada cuadro representa un día de las últimas 12 semanas. Cuanto más brillante e intenso es el color, más sueños registraste ese día."
) {
    if (cells.isEmpty()) return
    val progress = rememberChartProgress(cells.size to cells.sumOf { it.count })
    val emptyCell = MaterialTheme.colorScheme.surfaceContainerHighest

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_heatmap_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.GridView,
                    contentDescription = null,
                    tint = StarlightGold,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text("Calendario de calor", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Últimas 12 semanas de registros (más intenso = más sueños)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val rows = 7
            val cols = ceil(cells.size / rows.toFloat()).toInt().coerceAtLeast(1)

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
                    .testTag("stats_heatmap_canvas")
            ) {
                val gap = 4.dp.toPx()
                val cellW = ((size.width - gap * (cols - 1)) / cols.toFloat()).coerceAtLeast(4f)
                val cellH = ((size.height - gap * (rows - 1)) / rows.toFloat()).coerceAtLeast(4f)

                cells.forEachIndexed { idx, cell ->
                    val col = idx / rows
                    val row = idx % rows
                    val left = col * (cellW + gap)
                    val top = row * (cellH + gap)
                    val baseColor = when (cell.intensity) {
                        0 -> emptyCell
                        1 -> MoonLavender.copy(alpha = 0.35f)
                        2 -> MoonLavender.copy(alpha = 0.62f)
                        3 -> LucidCyan.copy(alpha = 0.78f)
                        else -> StarlightGold
                    }
                    val color = if (cell.intensity == 0) {
                        emptyCell
                    } else {
                        baseColor.copy(alpha = baseColor.alpha * progress)
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left, top),
                        size = Size(cellW, cellH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatsLegendDot(color = emptyCell, label = "0")
                StatsLegendDot(color = MoonLavender.copy(alpha = 0.45f), label = "Bajo")
                StatsLegendDot(color = LucidCyan.copy(alpha = 0.8f), label = "Medio")
                StatsLegendDot(color = StarlightGold, label = "Alto")
            }

            if (helpText.isNotBlank()) {
                ChartHelpCaption(text = helpText)
            }
        }
    }
}

data class SimpleBarEntry(
    val label: String,
    val value: Float,
    val formattedValue: String,
    val color: Color,
    val testTag: String? = null,
    val onClick: (() -> Unit)? = null
)

@Composable
fun SimpleAnimatedBarsCard(
    title: String,
    subtitle: String,
    entries: List<SimpleBarEntry>,
    icon: ImageVector,
    iconTint: Color,
    testTag: String,
    helpText: String? = null
) {
    if (entries.isEmpty()) return
    val progress = rememberChartProgress(entries.size to testTag)
    val maxValue = entries.maxOf { it.value }.coerceAtLeast(1f)
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            entries.forEach { entry ->
                val ratio = (entry.value / maxValue).coerceIn(0f, 1f) * progress
                val rowModifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .let { base ->
                        if (entry.onClick != null) base.clickable { entry.onClick.invoke() } else base
                    }
                    .let { base ->
                        if (entry.testTag != null) base.testTag(entry.testTag) else base
                    }
                    .padding(vertical = 3.dp)

                Column(
                    modifier = rowModifier,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = entry.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = entry.formattedValue,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = entry.color
                        )
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                    ) {
                        val corner = CornerRadius(size.height / 2f, size.height / 2f)
                        drawRoundRect(color = trackColor, size = size, cornerRadius = corner)
                        val barW = (size.width * ratio).coerceAtLeast(if (entry.value > 0f) 6.dp.toPx() else 0f)
                        if (barW > 0f) {
                            drawRoundRect(
                                color = entry.color,
                                size = Size(barW, size.height),
                                cornerRadius = corner
                            )
                        }
                    }
                }
            }
            if (!helpText.isNullOrBlank()) {
                ChartHelpCaption(text = helpText)
            }
        }
    }
}

@Composable
internal fun StatsLegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            modifier = Modifier.size(9.dp),
            shape = CircleShape,
            color = color
        ) {}
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

fun dreamTypeChartColor(type: DreamType): Color = when (type) {
    DreamType.LUCIDO -> LucidCyan
    DreamType.PESADILLA -> NightmareCoral
    DreamType.RECURRENTE -> RecurrentViolet
    DreamType.NORMAL -> MoonLavender
    DreamType.RARO,
    DreamType.VIVIDO,
    DreamType.VUELO,
    DreamType.FALSO_DESPERTAR,
    DreamType.PARALISIS,
    DreamType.PROFETICO,
    DreamType.NOSTALGICO,
    DreamType.EROTICO,
    DreamType.INFANCIA,
    DreamType.DIFUNTOS,
    DreamType.ANSIEDAD,
    DreamType.FRAGMENTADO -> dreamTypeVisuals(type).accent
}

fun dreamTypeStatColor(item: DreamTypeStatItem): Color {
    return if (!item.customTypeName.isNullOrBlank()) {
        parseHexColorOrDefault(item.customColorHex, MoonLavender)
    } else {
        dreamTypeChartColor(item.type)
    }
}

fun seriesColorFor(option: StatsSeriesOption): Color {
    return when {
        option.key == StatsSeriesOption.KEY_TOTAL -> MoonLavender
        !option.customColorHex.isNullOrBlank() -> parseHexColorOrDefault(option.customColorHex, MoonLavender)
        option.builtInType != null -> dreamTypeChartColor(option.builtInType)
        else -> MoonLavender
    }
}
