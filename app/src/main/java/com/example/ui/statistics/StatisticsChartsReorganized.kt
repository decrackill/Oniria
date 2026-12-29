package com.example.ui.statistics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.DreamTypeStatItem
import com.example.domain.model.EmotionStatItem
import com.example.domain.model.QualityClarityMetric
import com.example.domain.model.RadarComparisonMode
import com.example.domain.model.SpanishStatsFormat
import com.example.domain.model.StatsSeriesOption
import com.example.domain.model.WeeklyEvolutionPoint
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.NightmareCoral
import com.example.ui.theme.RecurrentViolet
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.SyncedEmerald
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class PeriodSeriesPoint(
    val label: String,
    val fullLabel: String,
    val total: Int,
    val countsByTypeKey: Map<String, Int>
) {
    fun valueForSeries(key: String): Int =
        if (key == StatsSeriesOption.KEY_TOTAL) total else (countsByTypeKey[key] ?: 0)
}

@Composable
fun ChartHelpCaption(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(15.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
fun SeriesSelectorChipsRow(
    options: List<StatsSeriesOption>,
    selectedKeys: Set<String>,
    onToggleKey: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "Series visibles (elige una o varias)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("stats_series_selector_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { option ->
                val color = seriesColorFor(option)
                val selected = option.key in selectedKeys
                val safeKey = option.key.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                FilterChip(
                    selected = selected,
                    onClick = { onToggleKey(option.key) },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(color)
                        )
                    },
                    label = { Text(option.label, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = color.copy(alpha = 0.22f),
                        selectedLabelColor = MaterialTheme.colorScheme.onSurface
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        selectedBorderColor = color.copy(alpha = 0.72f)
                    ),
                    modifier = Modifier.testTag("stats_series_chip_$safeKey")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiSeriesAdaptiveChartCard(
    title: String,
    subtitle: String,
    points: List<PeriodSeriesPoint>,
    selectedSeries: List<StatsSeriesOption>,
    helpText: String,
    testTagPrefix: String,
    icon: ImageVector = Icons.Outlined.ShowChart
) {
    if (points.isEmpty()) return
    val activeSeries = selectedSeries.ifEmpty { listOf(StatsSeriesOption.TOTAL) }
    val useLineChart = points.size >= 3
    val progress = rememberChartProgress(
        Triple(points.size, activeSeries.map { it.key }, testTagPrefix)
    )
    val textMeasurer = rememberTextMeasurer()
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f)
    val axisLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val valueLabelColor = MaterialTheme.colorScheme.onSurface

    val rawMax = remember(points, activeSeries) {
        points.maxOfOrNull { pt ->
            activeSeries.maxOfOrNull { s -> pt.valueForSeries(s.key) } ?: 0
        } ?: 1
    }
    val maxY = rawMax.coerceAtLeast(1)
    val yTickMid = if (maxY <= 1) null else (maxY / 2f).roundToInt()

    var selectedIndex by remember(points.size, testTagPrefix) { mutableStateOf<Int?>(null) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = seriesColorFor(activeSeries.first()),
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (useLineChart) {
                            "$subtitle · líneas (${points.size} períodos)"
                        } else {
                            "$subtitle · barras (${points.size} período${if (points.size == 1) "" else "s"})"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                activeSeries.forEach { option ->
                    StatsLegendDot(color = seriesColorFor(option), label = option.label)
                }
            }

            val axisTextStyle = TextStyle(color = axisLabelColor, fontSize = 10.sp)
            val valueTextStyle = TextStyle(
                color = valueLabelColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(if (useLineChart) "${testTagPrefix}_mode_line" else "${testTagPrefix}_mode_bars")
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(184.dp)
                        .testTag("${testTagPrefix}_canvas")
                        .pointerInput(points.size, useLineChart) {
                            detectTapGestures { offset ->
                                val leftPad = 30.dp.toPx()
                                val rightPad = 12.dp.toPx()
                                val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                                val relX = (offset.x - leftPad).coerceIn(0f, plotW)
                                val tappedIdx = if (points.size == 1) {
                                    0
                                } else if (useLineChart) {
                                    ((relX / plotW) * (points.size - 1)).roundToInt()
                                        .coerceIn(0, points.lastIndex)
                                } else {
                                    ((relX / plotW) * points.size).toInt()
                                        .coerceIn(0, points.lastIndex)
                                }
                                selectedIndex = if (selectedIndex == tappedIdx) null else tappedIdx
                            }
                        }
                ) {
                    val leftPad = 30.dp.toPx()
                    val rightPad = 12.dp.toPx()
                    val topPad = 20.dp.toPx()
                    val bottomPad = 12.dp.toPx()
                    val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                    val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))

                    // Y-axis ticks & dashed horizontal guides
                    val tickValues = buildList {
                        add(maxY)
                        if (yTickMid != null && yTickMid != maxY && yTickMid != 0) add(yTickMid)
                        add(0)
                    }
                    tickValues.forEach { tick ->
                        val frac = tick.toFloat() / maxY.toFloat()
                        val y = topPad + plotH * (1f - frac)
                        drawLine(
                            color = gridColor,
                            start = Offset(leftPad, y),
                            end = Offset(size.width - rightPad, y),
                            strokeWidth = if (tick == 0) 1.2.dp.toPx() else 0.9.dp.toPx(),
                            pathEffect = if (tick == 0) null else dashEffect
                        )
                        val measured = textMeasurer.measure(tick.toString(), axisTextStyle)
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(
                                x = (leftPad - measured.size.width - 6.dp.toPx()).coerceAtLeast(0f),
                                y = y - measured.size.height / 2f
                            )
                        )
                    }

                    if (useLineChart) {
                        val stepX = plotW / (points.size - 1).toFloat()

                        selectedIndex?.let { selIdx ->
                            val sx = leftPad + stepX * selIdx
                            drawLine(
                                color = StarlightGold.copy(alpha = 0.55f),
                                start = Offset(sx, topPad),
                                end = Offset(sx, topPad + plotH),
                                strokeWidth = 1.5.dp.toPx()
                            )
                        }

                        activeSeries.forEachIndexed { sIdx, option ->
                            val color = seriesColorFor(option)
                            val linePath = Path()
                            val areaPath = Path()

                            points.forEachIndexed { idx, pt ->
                                val x = leftPad + stepX * idx
                                val frac = (pt.valueForSeries(option.key).toFloat() / maxY.toFloat())
                                    .coerceIn(0f, 1f) * progress
                                val y = topPad + plotH * (1f - frac)
                                if (idx == 0) {
                                    linePath.moveTo(x, y)
                                    areaPath.moveTo(x, topPad + plotH)
                                    areaPath.lineTo(x, y)
                                } else {
                                    linePath.lineTo(x, y)
                                    areaPath.lineTo(x, y)
                                }
                            }
                            if (sIdx == 0) {
                                val lastX = leftPad + stepX * points.lastIndex
                                areaPath.lineTo(lastX, topPad + plotH)
                                areaPath.close()
                                drawPath(
                                    path = areaPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(color.copy(alpha = 0.22f), Color.Transparent),
                                        startY = topPad,
                                        endY = topPad + plotH
                                    )
                                )
                            }
                            drawPath(
                                path = linePath,
                                color = color,
                                style = Stroke(
                                    width = if (sIdx == 0) 2.6.dp.toPx() else 2.2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }

                        activeSeries.forEach { option ->
                            val color = seriesColorFor(option)
                            points.forEachIndexed { idx, pt ->
                                val x = leftPad + stepX * idx
                                val frac = (pt.valueForSeries(option.key).toFloat() / maxY.toFloat())
                                    .coerceIn(0f, 1f) * progress
                                val y = topPad + plotH * (1f - frac)
                                val isSelected = selectedIndex == idx
                                drawCircle(
                                    color = color,
                                    radius = if (isSelected) 5.5.dp.toPx() else 3.8.dp.toPx(),
                                    center = Offset(x, y)
                                )
                            }
                        }
                    } else {
                        // < 3 periods: grouped vertical bars with exact value printed above each bar
                        val slotW = plotW / points.size.toFloat()
                        val maxSeriesToDraw = activeSeries.size.coerceAtLeast(1)
                        val groupW = (slotW * 0.74f).coerceAtMost(210.dp.toPx())
                        val gapBetweenBars = 6.dp.toPx()
                        val barW = ((groupW - gapBetweenBars * (maxSeriesToDraw - 1)) / maxSeriesToDraw)
                            .coerceIn(10.dp.toPx(), 42.dp.toPx())
                        val actualGroupW = barW * maxSeriesToDraw + gapBetweenBars * (maxSeriesToDraw - 1)

                        points.forEachIndexed { pIdx, pt ->
                            val slotCenter = leftPad + slotW * (pIdx + 0.5f)
                            if (selectedIndex == pIdx) {
                                drawRoundRect(
                                    color = StarlightGold.copy(alpha = 0.08f),
                                    topLeft = Offset(slotCenter - slotW * 0.44f, topPad),
                                    size = Size(slotW * 0.88f, plotH),
                                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                                )
                            }

                            val startX = slotCenter - actualGroupW / 2f
                            activeSeries.forEachIndexed { sIdx, option ->
                                val color = seriesColorFor(option)
                                val rawValue = pt.valueForSeries(option.key)
                                val frac = (rawValue.toFloat() / maxY.toFloat()).coerceIn(0f, 1f) * progress
                                val barH = if (rawValue > 0) (plotH * frac).coerceAtLeast(6.dp.toPx()) else 0f
                                val x = startX + sIdx * (barW + gapBetweenBars)
                                val yTop = topPad + plotH - barH

                                if (barH > 0f) {
                                    drawRoundRect(
                                        color = color,
                                        topLeft = Offset(x, yTop),
                                        size = Size(barW, barH),
                                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                    )
                                } else {
                                    drawLine(
                                        color = color.copy(alpha = 0.45f),
                                        start = Offset(x, topPad + plotH),
                                        end = Offset(x + barW, topPad + plotH),
                                        strokeWidth = 2.dp.toPx()
                                    )
                                }

                                val valueText = textMeasurer.measure(rawValue.toString(), valueTextStyle)
                                drawText(
                                    textLayoutResult = valueText,
                                    topLeft = Offset(
                                        x = x + (barW - valueText.size.width) / 2f,
                                        y = (yTop - valueText.size.height - 3.dp.toPx()).coerceAtLeast(0f)
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Interactive X-axis labels (tapping also inspects exact values)
            val labelsToDisplay = if (points.size <= 6) {
                points.mapIndexed { idx, pt -> idx to pt }
            } else {
                listOf(
                    0 to points.first(),
                    (points.size / 2) to points[points.size / 2],
                    points.lastIndex to points.last()
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 26.dp),
                horizontalArrangement = if (points.size == 1) Arrangement.Center else Arrangement.SpaceBetween
            ) {
                labelsToDisplay.forEach { (idx, pt) ->
                    val isSelected = selectedIndex == idx
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) StarlightGold.copy(alpha = 0.16f) else Color.Transparent
                            )
                            .clickable {
                                selectedIndex = if (selectedIndex == idx) null else idx
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("${testTagPrefix}_period_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = pt.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (isSelected) StarlightGold else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            selectedIndex?.let { selIdx ->
                points.getOrNull(selIdx)?.let { point ->
                    PeriodInspectCard(
                        title = point.fullLabel,
                        entries = activeSeries.map { option ->
                            Triple(
                                option.label,
                                SpanishStatsFormat.formatInt(point.valueForSeries(option.key)),
                                seriesColorFor(option)
                            )
                        },
                        onDismiss = { selectedIndex = null },
                        testTag = "${testTagPrefix}_inspect_card"
                    )
                }
            }

            ChartHelpCaption(text = helpText)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QualityClarityAdaptiveCard(
    points: List<WeeklyEvolutionPoint>,
    selectedMetric: QualityClarityMetric,
    onMetricSelect: (QualityClarityMetric) -> Unit,
    helpText: String = "Cómo leerla: promedio semanal de 1 a 5. Con 3 o más semanas ves la tendencia en líneas; con 1 o 2, barras con el valor exacto. Toca una semana para ver su detalle."
) {
    if (points.isEmpty()) return
    val useLineChart = points.size >= 3
    val progress = rememberChartProgress(Triple(points.size, selectedMetric, "qc"))
    val textMeasurer = rememberTextMeasurer()
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f)
    val axisLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val valueLabelColor = MaterialTheme.colorScheme.onSurface
    val axisTextStyle = TextStyle(color = axisLabelColor, fontSize = 10.sp)
    val valueTextStyle = TextStyle(
        color = valueLabelColor,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold
    )

    val showQuality = selectedMetric == QualityClarityMetric.CALIDAD || selectedMetric == QualityClarityMetric.AMBAS
    val showClarity = selectedMetric == QualityClarityMetric.CLARIDAD || selectedMetric == QualityClarityMetric.AMBAS
    var selectedIndex by remember(points.size, selectedMetric) { mutableStateOf<Int?>(null) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_weekly_quality_clarity_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Timeline,
                    contentDescription = null,
                    tint = SyncedEmerald,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Calidad y claridad por semana",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Escala de 1 a 5 · ${if (useLineChart) "líneas" else "barras"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QualityClarityMetric.entries.forEach { metric ->
                    FilterChip(
                        selected = selectedMetric == metric,
                        onClick = { onMetricSelect(metric) },
                        label = { Text(metric.labelEs) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("stats_qc_metric_${metric.name.lowercase()}")
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (showQuality) StatsLegendDot(color = SyncedEmerald, label = "Calidad")
                if (showClarity) StatsLegendDot(color = StarlightGold, label = "Claridad")
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(if (useLineChart) "stats_qc_mode_line" else "stats_qc_mode_bars")
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .testTag("stats_qc_canvas")
                        .pointerInput(points.size, useLineChart) {
                            detectTapGestures { offset ->
                                val leftPad = 26.dp.toPx()
                                val rightPad = 12.dp.toPx()
                                val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                                val relX = (offset.x - leftPad).coerceIn(0f, plotW)
                                val tappedIdx = if (points.size == 1) {
                                    0
                                } else if (useLineChart) {
                                    ((relX / plotW) * (points.size - 1)).roundToInt()
                                        .coerceIn(0, points.lastIndex)
                                } else {
                                    ((relX / plotW) * points.size).toInt()
                                        .coerceIn(0, points.lastIndex)
                                }
                                selectedIndex = if (selectedIndex == tappedIdx) null else tappedIdx
                            }
                        }
                ) {
                    val leftPad = 26.dp.toPx()
                    val rightPad = 12.dp.toPx()
                    val topPad = 20.dp.toPx()
                    val bottomPad = 10.dp.toPx()
                    val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                    val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                    val maxY = 5f

                    listOf(5, 3, 1, 0).forEach { tick ->
                        val frac = tick / maxY
                        val y = topPad + plotH * (1f - frac)
                        drawLine(
                            color = gridColor,
                            start = Offset(leftPad, y),
                            end = Offset(size.width - rightPad, y),
                            strokeWidth = if (tick == 0) 1.2.dp.toPx() else 0.9.dp.toPx(),
                            pathEffect = if (tick == 0) null else dashEffect
                        )
                        val measured = textMeasurer.measure(tick.toString(), axisTextStyle)
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(
                                x = (leftPad - measured.size.width - 6.dp.toPx()).coerceAtLeast(0f),
                                y = y - measured.size.height / 2f
                            )
                        )
                    }

                    val activeDefs = buildList {
                        if (showQuality) add(Triple("Calidad", SyncedEmerald) { p: WeeklyEvolutionPoint -> p.averageQuality })
                        if (showClarity) add(Triple("Claridad", StarlightGold) { p: WeeklyEvolutionPoint -> p.averageClarity })
                    }

                    if (useLineChart) {
                        val stepX = plotW / (points.size - 1).toFloat()
                        selectedIndex?.let { selIdx ->
                            val sx = leftPad + stepX * selIdx
                            drawLine(
                                color = LucidCyan.copy(alpha = 0.55f),
                                start = Offset(sx, topPad),
                                end = Offset(sx, topPad + plotH),
                                strokeWidth = 1.5.dp.toPx()
                            )
                        }

                        activeDefs.forEachIndexed { sIdx, def ->
                            val color = def.second
                            val getter = def.third
                            val path = Path()
                            points.forEachIndexed { idx, pt ->
                                val x = leftPad + stepX * idx
                                val frac = (getter(pt) / maxY).coerceIn(0f, 1f) * progress
                                val y = topPad + plotH * (1f - frac)
                                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(
                                path = path,
                                color = color,
                                style = Stroke(
                                    width = if (sIdx == 0) 2.6.dp.toPx() else 2.2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }

                        activeDefs.forEach { def ->
                            val color = def.second
                            val getter = def.third
                            points.forEachIndexed { idx, pt ->
                                val x = leftPad + stepX * idx
                                val frac = (getter(pt) / maxY).coerceIn(0f, 1f) * progress
                                val y = topPad + plotH * (1f - frac)
                                drawCircle(
                                    color = color,
                                    radius = if (selectedIndex == idx) 5.5.dp.toPx() else 3.8.dp.toPx(),
                                    center = Offset(x, y)
                                )
                            }
                        }
                    } else {
                        val slotW = plotW / points.size.toFloat()
                        val gap = 8.dp.toPx()
                        val barW = ((slotW * 0.6f - gap * (activeDefs.size - 1)) / activeDefs.size)
                            .coerceIn(18.dp.toPx(), 46.dp.toPx())
                        val totalGroupW = barW * activeDefs.size + gap * (activeDefs.size - 1)

                        points.forEachIndexed { pIdx, pt ->
                            val slotCenter = leftPad + slotW * (pIdx + 0.5f)
                            val startX = slotCenter - totalGroupW / 2f
                            activeDefs.forEachIndexed { sIdx, def ->
                                val color = def.second
                                val value = def.third(pt)
                                val frac = (value / maxY).coerceIn(0f, 1f) * progress
                                val barH = (plotH * frac).coerceAtLeast(if (value > 0f) 6.dp.toPx() else 0f)
                                val x = startX + sIdx * (barW + gap)
                                val yTop = topPad + plotH - barH

                                if (barH > 0f) {
                                    drawRoundRect(
                                        color = color,
                                        topLeft = Offset(x, yTop),
                                        size = Size(barW, barH),
                                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                    )
                                }
                                val formatted = SpanishStatsFormat.formatDecimal(value, 1)
                                val measured = textMeasurer.measure(formatted, valueTextStyle)
                                drawText(
                                    textLayoutResult = measured,
                                    topLeft = Offset(
                                        x = x + (barW - measured.size.width) / 2f,
                                        y = (yTop - measured.size.height - 3.dp.toPx()).coerceAtLeast(0f)
                                    )
                                )
                            }
                        }
                    }
                }
            }

            val labelsToDisplay = if (points.size <= 5) {
                points.mapIndexed { idx, pt -> idx to pt }
            } else {
                listOf(
                    0 to points.first(),
                    (points.size / 2) to points[points.size / 2],
                    points.lastIndex to points.last()
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp),
                horizontalArrangement = if (points.size == 1) Arrangement.Center else Arrangement.SpaceBetween
            ) {
                labelsToDisplay.forEach { (idx, pt) ->
                    val isSelected = selectedIndex == idx
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) LucidCyan.copy(alpha = 0.16f) else Color.Transparent
                            )
                            .clickable {
                                selectedIndex = if (selectedIndex == idx) null else idx
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("stats_qc_period_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = pt.shortLabelEs,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (isSelected) LucidCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            selectedIndex?.let { selIdx ->
                points.getOrNull(selIdx)?.let { point ->
                    val inspectEntries = buildList {
                        if (showQuality) {
                            add(Triple("Calidad", "${SpanishStatsFormat.formatDecimal(point.averageQuality, 1)} / 5", SyncedEmerald))
                        }
                        if (showClarity) {
                            add(Triple("Claridad", "${SpanishStatsFormat.formatDecimal(point.averageClarity, 1)} / 5", StarlightGold))
                        }
                    }
                    PeriodInspectCard(
                        title = point.labelEs,
                        entries = inspectEntries,
                        onDismiss = { selectedIndex = null },
                        testTag = "stats_qc_inspect_card"
                    )
                }
            }

            ChartHelpCaption(text = helpText)
        }
    }
}

@Composable
private fun PeriodInspectCard(
    title: String,
    entries: List<Triple<String, String, Color>>,
    onDismiss: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, StarlightGold.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = StarlightGold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Cerrar detalle",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            entries.forEach { (label, value, color) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatsLegendDot(color = color, label = label)
                    Text(
                        text = value,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = color
                    )
                }
            }
        }
    }
}

private data class RadarAxisItem(
    val label: String,
    val count: Int,
    val percentage: Float,
    val color: Color
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RadarComparisonCard(
    mode: RadarComparisonMode,
    emotions: List<EmotionStatItem>,
    dreamTypes: List<DreamTypeStatItem>,
    onModeSelect: (RadarComparisonMode) -> Unit,
    helpText: String = "Cómo leerla: cada vértice es una categoría del periodo seleccionado. Cuanto más se acerca el polígono al borde exterior, mayor es su frecuencia relativa."
) {
    val axes = remember(mode, emotions, dreamTypes) {
        when (mode) {
            RadarComparisonMode.EMOCIONES -> emotions.take(6).mapIndexed { idx, item ->
                val color = when (idx % 4) {
                    0 -> RecurrentViolet
                    1 -> LucidCyan
                    2 -> StarlightGold
                    else -> NightmareCoral
                }
                RadarAxisItem(
                    label = item.label,
                    count = item.count,
                    percentage = item.percentage,
                    color = color
                )
            }
            RadarComparisonMode.TIPOS -> dreamTypes.take(6).map { item ->
                RadarAxisItem(
                    label = item.label,
                    count = item.count,
                    percentage = item.percentage,
                    color = dreamTypeStatColor(item)
                )
            }
        }
    }

    val accent = if (mode == RadarComparisonMode.EMOCIONES) RecurrentViolet else LucidCyan
    val progress = rememberChartProgress(mode to axes.size)
    val textMeasurer = rememberTextMeasurer()
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val labelColor = MaterialTheme.colorScheme.onSurface

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_radar_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Radar,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Radar comparativo",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Respeta el rango de fechas activo",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RadarComparisonMode.entries.forEach { option ->
                    FilterChip(
                        selected = mode == option,
                        onClick = { onModeSelect(option) },
                        label = { Text(option.labelEs) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.22f),
                            selectedLabelColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.testTag("stats_radar_mode_${option.name.lowercase()}")
                    )
                }
            }

            if (axes.size < 3) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Se necesitan al menos 3 ${mode.labelEs.lowercase()} distintas en este rango para formar el radar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    axes.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatsLegendDot(color = item.color, label = item.label)
                            Text(
                                text = "${SpanishStatsFormat.formatInt(item.count)} · ${SpanishStatsFormat.formatPercent(item.percentage)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = item.color
                            )
                        }
                    }
                }
            } else {
                val maxVal = axes.maxOf { it.count }.coerceAtLeast(1).toFloat()
                val labelStyle = TextStyle(
                    color = labelColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(228.dp)
                        .testTag("stats_radar_canvas")
                ) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = (size.minDimension * 0.34f).coerceAtLeast(40f)
                    val count = axes.size
                    val angleStep = (2.0 * PI) / count.toDouble()

                    // Concentric polygon grid rings
                    listOf(0.33f, 0.66f, 1f).forEach { ringFrac ->
                        val ringPath = Path()
                        for (i in 0 until count) {
                            val angle = -PI / 2.0 + i * angleStep
                            val x = center.x + (cos(angle) * radius * ringFrac).toFloat()
                            val y = center.y + (sin(angle) * radius * ringFrac).toFloat()
                            if (i == 0) ringPath.moveTo(x, y) else ringPath.lineTo(x, y)
                        }
                        ringPath.close()
                        drawPath(
                            path = ringPath,
                            color = gridColor,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }

                    // Radial spokes & labels
                    for (i in 0 until count) {
                        val angle = -PI / 2.0 + i * angleStep
                        val endX = center.x + (cos(angle) * radius).toFloat()
                        val endY = center.y + (sin(angle) * radius).toFloat()
                        drawLine(
                            color = gridColor,
                            start = center,
                            end = Offset(endX, endY),
                            strokeWidth = 0.9.dp.toPx()
                        )

                        val shortName = if (axes[i].label.length > 12) {
                            axes[i].label.take(11) + "…"
                        } else {
                            axes[i].label
                        }
                        val measured = textMeasurer.measure(shortName, labelStyle)
                        val labelRadius = radius + 20.dp.toPx()
                        val lx = center.x + (cos(angle) * labelRadius).toFloat() - measured.size.width / 2f
                        val ly = center.y + (sin(angle) * labelRadius).toFloat() - measured.size.height / 2f
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(
                                x = lx.coerceIn(2f, (size.width - measured.size.width - 2f).coerceAtLeast(2f)),
                                y = ly.coerceIn(2f, (size.height - measured.size.height - 2f).coerceAtLeast(2f))
                            )
                        )
                    }

                    // Data polygon
                    val dataPath = Path()
                    axes.forEachIndexed { i, axis ->
                        val angle = -PI / 2.0 + i * angleStep
                        val frac = ((axis.count.toFloat() / maxVal).coerceIn(0.08f, 1f)) * progress
                        val x = center.x + (cos(angle) * radius * frac).toFloat()
                        val y = center.y + (sin(angle) * radius * frac).toFloat()
                        if (i == 0) dataPath.moveTo(x, y) else dataPath.lineTo(x, y)
                    }
                    dataPath.close()
                    drawPath(path = dataPath, color = accent.copy(alpha = 0.24f))
                    drawPath(
                        path = dataPath,
                        color = accent,
                        style = Stroke(width = 2.2.dp.toPx(), join = StrokeJoin.Round)
                    )

                    axes.forEachIndexed { i, axis ->
                        val angle = -PI / 2.0 + i * angleStep
                        val frac = ((axis.count.toFloat() / maxVal).coerceIn(0.08f, 1f)) * progress
                        val x = center.x + (cos(angle) * radius * frac).toFloat()
                        val y = center.y + (sin(angle) * radius * frac).toFloat()
                        drawCircle(color = axis.color, radius = 4.2.dp.toPx(), center = Offset(x, y))
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    axes.forEach { axis ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(axis.color)
                                )
                                Text(
                                    text = "${axis.label}: ${SpanishStatsFormat.formatInt(axis.count)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            ChartHelpCaption(text = helpText)
        }
    }
}
