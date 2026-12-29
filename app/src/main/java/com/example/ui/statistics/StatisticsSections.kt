package com.example.ui.statistics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.DreamStatisticsExtendedReport
import com.example.domain.model.EmotionRangePreset
import com.example.domain.model.SpanishStatsFormat
import com.example.domain.model.StatisticsSection
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.StarlightGold

@Composable
fun StatisticsSectionTabsRow(
    selectedSection: StatisticsSection,
    onSectionSelect: (StatisticsSection) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("stats_section_tabs"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StatisticsSection.entries.forEach { section ->
            val selected = selectedSection == section
            FilterChip(
                selected = selected,
                onClick = { onSectionSelect(section) },
                label = { Text(section.labelEs) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.testTag("stats_section_${section.name.lowercase()}")
            )
        }
    }
}

@Composable
fun SparseDataNoticeBanner(totalDreams: Int) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_sparse_data_banner"),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.52f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, StarlightGold.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = StarlightGold,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Aún tienes pocos datos ($totalDreams de 10 sueños recomendados). Los gráficos ya están visibles y ganarán precisión con cada registro.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun ExtendedSummaryHighlightsRow(extended: DreamStatisticsExtendedReport) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_extended_kpis"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HighlightKpiCard(
                label = "Racha actual",
                value = "${SpanishStatsFormat.formatInt(extended.currentStreakDays)} días",
                subtitle = "Máxima: ${SpanishStatsFormat.formatInt(extended.longestStreakDays)} d",
                accent = StarlightGold,
                modifier = Modifier
                    .weight(1f)
                    .testTag("stats_kpi_streak")
            )
            HighlightKpiCard(
                label = "Emoción principal",
                value = extended.mostFrequentEmotion?.label ?: "—",
                subtitle = extended.mostFrequentEmotion?.let {
                    "${SpanishStatsFormat.formatInt(it.count)} sueño(s)"
                } ?: "Sin registros",
                accent = MoonLavender,
                modifier = Modifier
                    .weight(1f)
                    .testTag("stats_kpi_top_emotion")
            )
        }
        extended.bestWeek?.let { best ->
            HighlightKpiCard(
                label = "Mejor semana",
                value = best.labelEs,
                subtitle = "${SpanishStatsFormat.formatInt(best.totalCount)} sueño(s) · ${SpanishStatsFormat.formatInt(best.lucidCount)} lúcido(s)",
                accent = LucidCyan,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stats_kpi_best_week")
            )
        }
    }
}

@Composable
private fun HighlightKpiCard(
    label: String,
    value: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun EmotionRangeSelectorRow(
    selectedRange: EmotionRangePreset,
    onRangeSelect: (EmotionRangePreset) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("stats_emotion_range_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EmotionRangePreset.entries.forEach { preset ->
            FilterChip(
                selected = selectedRange == preset,
                onClick = { onRangeSelect(preset) },
                label = { Text(preset.labelEs) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.testTag("stats_emotion_range_${preset.name.lowercase()}")
            )
        }
    }
}

@Composable
fun SectionEmptyInfoCard(
    icon: ImageVector,
    title: String,
    description: String,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
