package com.example.ui.statistics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.VerifiedUser
import com.example.domain.model.DreamType
import com.example.domain.model.EmotionRangePreset
import com.example.domain.model.EmotionStatItem
import com.example.domain.model.MonthlyEvolutionPoint
import com.example.domain.model.QualityClarityMetric
import com.example.domain.model.RadarComparisonMode
import com.example.domain.model.SpanishStatsFormat
import com.example.domain.model.StatisticsSection
import com.example.domain.model.StatsDatePreset
import com.example.domain.model.StatsSeriesOption
import com.example.domain.model.StatsSymbolFilter
import com.example.domain.model.SymbolCategory
import com.example.domain.model.SymbolStatItem
import com.example.ui.components.SubtleStarfieldBackground
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.NightmareCoral
import com.example.ui.theme.RecurrentViolet
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.SyncedEmerald
import com.example.ui.util.formatShortDate
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DreamStatisticsScreen(
    uiState: DreamStatisticsUiState,
    onBackClick: () -> Unit,
    onPresetSelect: (StatsDatePreset) -> Unit,
    onDateRangeChange: (Long?, Long?) -> Unit,
    onClearDateFilter: () -> Unit,
    onSymbolFilterSelect: (StatsSymbolFilter) -> Unit,
    onSectionSelect: (StatisticsSection) -> Unit = {},
    onEmotionRangeSelect: (EmotionRangePreset) -> Unit = {},
    onDreamTypeClick: (DreamType) -> Unit = {},
    onCustomDreamTypeClick: (String) -> Unit = {},
    onEmotionClick: (EmotionStatItem) -> Unit = {},
    onSymbolClick: (SymbolStatItem) -> Unit = {},
    onToggleSeriesKey: (String) -> Unit = {},
    onQualityClarityMetricSelect: (QualityClarityMetric) -> Unit = {},
    onRadarModeSelect: (RadarComparisonMode) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var pickingFromDate by remember { mutableStateOf(false) }
    var pickingToDate by remember { mutableStateOf(false) }
    var showHeatmapInTypesTab by remember { mutableStateOf(false) }
    var showPlacesInSymbolsTab by remember { mutableStateOf(false) }
    var showAlarmHourInLucidityTab by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.nav_statistics),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Patrones de tus sueños: tipos, emociones, símbolos y evolución.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("stats_screen_subtitle")
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.testTag("stats_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.92f)
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            SubtleStarfieldBackground(
                alphaMultiplier = 0.72f,
                nebulaAccent = MoonLavender
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .testTag("stats_lazy_column"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "section_tabs") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatisticsSectionTabsRow(
                            selectedSection = uiState.selectedSection,
                            onSectionSelect = onSectionSelect
                        )
                        Text(
                            text = uiState.selectedSection.descriptionEs,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .testTag("stats_tab_description")
                        )
                    }
                }

                item(key = "date_filter") {
                    DateFilterSectionCard(
                        uiState = uiState,
                        onPresetSelect = onPresetSelect,
                        onPickFromClick = { pickingFromDate = true },
                        onPickToClick = { pickingToDate = true },
                        onClearDateFilter = onClearDateFilter
                    )
                }

                if (uiState.extended.hasSparseData && !uiState.isLoading) {
                    item(key = "sparse_data_banner") {
                        SparseDataNoticeBanner(totalDreams = uiState.report.totalDreams)
                    }
                }

                when {
                    uiState.isLoading -> {
                        item(key = "loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    uiState.selectedSection == StatisticsSection.MEDITACION -> {
                        if (uiState.extended.meditationMinutesByWeek.isEmpty()) {
                            item(key = "meditation_empty") {
                                SectionEmptyInfoCard(
                                    icon = Icons.Outlined.SelfImprovement,
                                    title = "Aún no hay sesiones de meditación",
                                    description = "Completa una práctica en la sección Meditar para ver tus minutos por semana.",
                                    testTag = "stats_meditation_empty"
                                )
                            }
                        } else {
                            item(key = "meditation_weekly_bars") {
                                SimpleAnimatedBarsCard(
                                    title = "Minutos de meditación por semana",
                                    subtitle = "Solo semanas con práctica registrada",
                                    entries = uiState.extended.meditationMinutesByWeek.map { wk ->
                                        SimpleBarEntry(
                                            label = "Semana del ${wk.shortLabelEs}",
                                            value = wk.totalMinutes,
                                            formattedValue = "${SpanishStatsFormat.formatDecimal(wk.totalMinutes, 1)} min (${wk.sessionCount})",
                                            color = SyncedEmerald
                                        )
                                    },
                                    icon = Icons.Outlined.SelfImprovement,
                                    iconTint = SyncedEmerald,
                                    testTag = "stats_meditation_weekly_card",
                                    helpText = "Cómo leerla: cada barra suma los minutos completados en esa semana y entre paréntesis indica cuántas sesiones realizaste."
                                )
                            }
                        }
                    }

                    uiState.selectedSection == StatisticsSection.SONIDOS -> {
                        if (uiState.extended.sleepSoundsByType.isEmpty()) {
                            item(key = "sounds_empty") {
                                SectionEmptyInfoCard(
                                    icon = Icons.Outlined.GraphicEq,
                                    title = "Sin eventos del monitor de sonidos",
                                    description = "Activa el monitor opcional en Noche lúcida para ver el desglose por tipo de sonido.",
                                    testTag = "stats_sounds_empty"
                                )
                            }
                        } else {
                            item(key = "sounds_by_type_bars") {
                                SimpleAnimatedBarsCard(
                                    title = "Eventos del monitor por tipo",
                                    subtitle = "Clasificación local de sonidos capturados",
                                    entries = uiState.extended.sleepSoundsByType.map { item ->
                                        SimpleBarEntry(
                                            label = item.category.displayName,
                                            value = item.count.toFloat(),
                                            formattedValue = "${SpanishStatsFormat.formatInt(item.count)} (${SpanishStatsFormat.formatPercent(item.percentage)})",
                                            color = LucidCyan
                                        )
                                    },
                                    icon = Icons.Outlined.GraphicEq,
                                    iconTint = LucidCyan,
                                    testTag = "stats_sounds_type_card",
                                    helpText = "Cómo leerla: muestra cuántos fragmentos nocturnos se clasificaron en cada categoría y su peso sobre el total detectado."
                                )
                            }
                        }
                    }

                    uiState.selectedSection == StatisticsSection.LUCIDEZ -> {
                        val hasRc = uiState.extended.realityChecksByDay.isNotEmpty()
                        val hasAlarmHour = uiState.extended.lucidByFirstAlarmHour.isNotEmpty()
                        if (uiState.report.totalDreams == 0 && !hasRc && !hasAlarmHour) {
                            item(key = "lucidity_empty") {
                                EmptyStatisticsCard(
                                    hasDateFilter = uiState.hasDateFilter,
                                    onClearDateFilter = onClearDateFilter
                                )
                            }
                        } else {
                            if (uiState.report.totalDreams > 0) {
                                item(key = "lucidity_monthly_line") {
                                    DualLineEvolutionCard(
                                        title = "Evolución mensual de lucidez",
                                        subtitle = "Total de sueños frente a sueños lúcidos",
                                        primaryLabel = "Total",
                                        secondaryLabel = "Lúcidos",
                                        primaryColor = MoonLavender,
                                        secondaryColor = LucidCyan,
                                        points = uiState.report.monthlyEvolution.map {
                                            LineChartSeriesPoint(
                                                label = it.shortLabelEs,
                                                primaryValue = it.totalCount.toFloat(),
                                                secondaryValue = it.lucidCount.toFloat()
                                            )
                                        },
                                        testTagPrefix = "stats_lucidity_monthly_line",
                                        helpText = "Cómo leerla: compara cuántos sueños registraste cada mes frente a cuántos fueron lúcidos para ver tu progreso en lucidez."
                                    )
                                }
                            }
                            if (hasRc && hasAlarmHour) {
                                item(key = "lucidity_secondary_toggle") {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        FilterChip(
                                            selected = !showAlarmHourInLucidityTab,
                                            onClick = { showAlarmHourInLucidityTab = false },
                                            label = { Text("Pruebas de realidad") },
                                            modifier = Modifier.testTag("stats_lucidity_toggle_rc")
                                        )
                                        FilterChip(
                                            selected = showAlarmHourInLucidityTab,
                                            onClick = { showAlarmHourInLucidityTab = true },
                                            label = { Text("Primera alarma") },
                                            modifier = Modifier.testTag("stats_lucidity_toggle_alarm")
                                        )
                                    }
                                }
                            }
                            if (hasRc && (!hasAlarmHour || !showAlarmHourInLucidityTab)) {
                                item(key = "rc_daily_bars") {
                                    SimpleAnimatedBarsCard(
                                        title = "Pruebas de realidad por día",
                                        subtitle = "Total completadas y veces «atento»",
                                        entries = uiState.extended.realityChecksByDay.takeLast(14).map { rc ->
                                            SimpleBarEntry(
                                                label = rc.labelEs,
                                                value = rc.completedCount.toFloat(),
                                                formattedValue = "${SpanishStatsFormat.formatInt(rc.completedCount)} · ${SpanishStatsFormat.formatInt(rc.attentiveCount)} atento",
                                                color = StarlightGold
                                            )
                                        },
                                        icon = Icons.Outlined.VerifiedUser,
                                        iconTint = StarlightGold,
                                        testTag = "stats_rc_daily_card",
                                        helpText = "Cómo leerla: cada barra cuenta las pruebas completadas ese día e indica cuántas respondiste con atención plena."
                                    )
                                }
                            } else if (hasAlarmHour) {
                                item(key = "lucid_alarm_hour_bars") {
                                    SimpleAnimatedBarsCard(
                                        title = "Lucidez según la hora de la primera alarma",
                                        subtitle = "Porcentaje de sueños lúcidos en noches registradas",
                                        entries = uiState.extended.lucidByFirstAlarmHour.map { bucket ->
                                            SimpleBarEntry(
                                                label = bucket.labelEs,
                                                value = bucket.lucidRatePercent,
                                                formattedValue = "${SpanishStatsFormat.formatPercent(bucket.lucidRatePercent)} (${bucket.lucidCount}/${bucket.totalNights})",
                                                color = LucidCyan
                                            )
                                        },
                                        icon = Icons.Outlined.Alarm,
                                        iconTint = LucidCyan,
                                        testTag = "stats_lucid_alarm_hour_card",
                                        helpText = "Cómo leerla: muestra el porcentaje de sueños lúcidos asociados a cada hora de tu primera alarma de Noche lúcida."
                                    )
                                }
                            }
                        }
                    }

                    uiState.report.totalDreams == 0 -> {
                        item(key = "empty") {
                            EmptyStatisticsCard(
                                hasDateFilter = uiState.hasDateFilter,
                                onClearDateFilter = onClearDateFilter
                            )
                        }
                    }

                    uiState.selectedSection == StatisticsSection.TIPOS -> {
                        item(key = "dream_type_donut") {
                            DreamTypeDonutCard(
                                items = uiState.extended.dreamTypeDistribution,
                                totalDreams = uiState.report.totalDreams,
                                onTypeClick = onDreamTypeClick,
                                onCustomTypeClick = onCustomDreamTypeClick
                            )
                        }
                        item(key = "types_secondary_toggle") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = !showHeatmapInTypesTab,
                                    onClick = { showHeatmapInTypesTab = false },
                                    label = { Text("Calidad y claridad") },
                                    modifier = Modifier.testTag("stats_types_secondary_qc")
                                )
                                FilterChip(
                                    selected = showHeatmapInTypesTab,
                                    onClick = { showHeatmapInTypesTab = true },
                                    label = { Text("Calendario de calor") },
                                    modifier = Modifier.testTag("stats_types_secondary_heatmap")
                                )
                            }
                        }
                        if (!showHeatmapInTypesTab) {
                            if (uiState.extended.weeklyEvolution.isNotEmpty()) {
                                item(key = "weekly_quality_clarity") {
                                    QualityClarityAdaptiveCard(
                                        points = uiState.extended.weeklyEvolution.takeLast(12),
                                        selectedMetric = uiState.qualityClarityMetric,
                                        onMetricSelect = onQualityClarityMetricSelect
                                    )
                                }
                            }
                        } else {
                            item(key = "heatmap_calendar") {
                                DreamHeatmapCalendarCard(cells = uiState.extended.heatmapDays)
                            }
                        }
                    }

                    uiState.selectedSection == StatisticsSection.EMOCIONES -> {
                        item(key = "top_emotions_only") {
                            val displayEmotions = if (uiState.emotionRange == EmotionRangePreset.ALL) {
                                uiState.report.topEmotions
                            } else {
                                uiState.extended.emotionBars
                            }
                            TopEmotionsCard(
                                emotions = displayEmotions,
                                selectedRange = uiState.emotionRange,
                                onRangeSelect = onEmotionRangeSelect,
                                onEmotionClick = onEmotionClick
                            )
                        }
                        item(key = "radar_comparison") {
                            RadarComparisonCard(
                                mode = uiState.radarMode,
                                emotions = uiState.report.topEmotions,
                                dreamTypes = uiState.extended.dreamTypeDistribution,
                                onModeSelect = onRadarModeSelect
                            )
                        }
                    }

                    uiState.selectedSection == StatisticsSection.SIMBOLOS -> {
                        item(key = "top_symbols_only") {
                            TopSymbolsCard(
                                selectedFilter = uiState.symbolFilter,
                                symbols = uiState.visibleSymbols,
                                onFilterSelect = onSymbolFilterSelect,
                                onSymbolClick = onSymbolClick
                            )
                        }
                        val hasPeople = uiState.report.topPeople.isNotEmpty()
                        val hasPlaces = uiState.report.topPlaces.isNotEmpty()
                        if (hasPeople && hasPlaces) {
                            item(key = "symbols_secondary_toggle") {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = !showPlacesInSymbolsTab,
                                        onClick = { showPlacesInSymbolsTab = false },
                                        label = { Text("Personas") },
                                        modifier = Modifier.testTag("stats_symbols_toggle_people")
                                    )
                                    FilterChip(
                                        selected = showPlacesInSymbolsTab,
                                        onClick = { showPlacesInSymbolsTab = true },
                                        label = { Text("Lugares") },
                                        modifier = Modifier.testTag("stats_symbols_toggle_places")
                                    )
                                }
                            }
                        }
                        if (hasPeople && (!hasPlaces || !showPlacesInSymbolsTab)) {
                            item(key = "people_bars_dedicated") {
                                SimpleAnimatedBarsCard(
                                    title = "Personas más frecuentes",
                                    subtitle = "Toca una persona para filtrar el diario",
                                    entries = uiState.report.topPeople.take(8).map { person ->
                                        SimpleBarEntry(
                                            label = person.name,
                                            value = person.count.toFloat(),
                                            formattedValue = "${SpanishStatsFormat.formatInt(person.count)} · ${SpanishStatsFormat.formatPercent(person.percentage)}",
                                            color = LucidCyan,
                                            onClick = { onSymbolClick(person) }
                                        )
                                    },
                                    icon = Icons.Outlined.PersonOutline,
                                    iconTint = LucidCyan,
                                    testTag = "stats_people_bars_card",
                                    helpText = "Cómo leerla: cuántas veces aparece cada persona en distintos sueños del periodo y su porcentaje sobre el total."
                                )
                            }
                        } else if (hasPlaces) {
                            item(key = "places_bars_dedicated") {
                                SimpleAnimatedBarsCard(
                                    title = "Lugares más frecuentes",
                                    subtitle = "Toca un lugar para filtrar el diario",
                                    entries = uiState.report.topPlaces.take(8).map { place ->
                                        SimpleBarEntry(
                                            label = place.name,
                                            value = place.count.toFloat(),
                                            formattedValue = "${SpanishStatsFormat.formatInt(place.count)} · ${SpanishStatsFormat.formatPercent(place.percentage)}",
                                            color = SyncedEmerald,
                                            onClick = { onSymbolClick(place) }
                                        )
                                    },
                                    icon = Icons.Outlined.Place,
                                    iconTint = SyncedEmerald,
                                    testTag = "stats_places_bars_card",
                                    helpText = "Cómo leerla: cuántas veces aparece cada lugar en distintos sueños del periodo y su porcentaje sobre el total."
                                )
                            }
                        }
                    }

                    else -> {
                        // RESUMEN: KPI summary tiles + shared series selector + max 2 charts (monthly & weekly)
                        item(key = "summary_kpis") {
                            StatisticsSummarySection(uiState = uiState)
                        }

                        item(key = "extended_summary_kpis") {
                            ExtendedSummaryHighlightsRow(extended = uiState.extended)
                        }

                        val selectedSeriesOptions = uiState.extended.availableSeries
                            .filter { it.key in uiState.selectedSeriesKeys }
                            .ifEmpty { listOf(StatsSeriesOption.TOTAL) }

                        item(key = "series_selector") {
                            SeriesSelectorChipsRow(
                                options = uiState.extended.availableSeries,
                                selectedKeys = uiState.selectedSeriesKeys,
                                onToggleKey = onToggleSeriesKey
                            )
                        }

                        item(key = "monthly_adaptive_chart") {
                            MultiSeriesAdaptiveChartCard(
                                title = "Sueños por mes",
                                subtitle = "Evolución mensual por tipo",
                                points = uiState.report.monthlyEvolution.map { pt ->
                                    PeriodSeriesPoint(
                                        label = pt.shortLabelEs,
                                        fullLabel = pt.labelEs,
                                        total = pt.totalCount,
                                        countsByTypeKey = pt.countsByTypeKey
                                    )
                                },
                                selectedSeries = selectedSeriesOptions,
                                helpText = "Cómo leerla: con 3 o más meses se muestra tendencia en líneas; con 1 o 2, barras con el número exacto arriba. Toca un mes para ver cada serie.",
                                testTagPrefix = "stats_monthly"
                            )
                        }

                        if (uiState.extended.weeklyEvolution.isNotEmpty()) {
                            item(key = "weekly_adaptive_chart") {
                                MultiSeriesAdaptiveChartCard(
                                    title = "Sueños por semana",
                                    subtitle = "Evolución semanal por tipo",
                                    points = uiState.extended.weeklyEvolution.takeLast(12).map { wk ->
                                        PeriodSeriesPoint(
                                            label = wk.shortLabelEs,
                                            fullLabel = wk.labelEs,
                                            total = wk.totalCount,
                                            countsByTypeKey = wk.countsByTypeKey
                                        )
                                    },
                                    selectedSeries = selectedSeriesOptions,
                                    helpText = "Cómo leerla: usa los chips de arriba para comparar tipos integrados y propios semana a semana. Toca una semana para inspeccionar sus cifras.",
                                    testTagPrefix = "stats_weekly",
                                    icon = Icons.Outlined.Timeline
                                )
                            }
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (pickingFromDate || pickingToDate) {
        val currentMillis = if (pickingFromDate) {
            uiState.dateFromMillis ?: System.currentTimeMillis()
        } else {
            uiState.dateToMillis ?: System.currentTimeMillis()
        }
        val initialUtc = remember(currentMillis) {
            val local = Calendar.getInstance().apply { timeInMillis = currentMillis }
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(
                    local.get(Calendar.YEAR),
                    local.get(Calendar.MONTH),
                    local.get(Calendar.DAY_OF_MONTH)
                )
            }.timeInMillis
        }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtc)

        DatePickerDialog(
            onDismissRequest = {
                pickingFromDate = false
                pickingToDate = false
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { selectedUtc ->
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = selectedUtc
                            }
                            val localMillis = Calendar.getInstance().apply {
                                clear()
                                set(
                                    utcCal.get(Calendar.YEAR),
                                    utcCal.get(Calendar.MONTH),
                                    utcCal.get(Calendar.DAY_OF_MONTH)
                                )
                            }.timeInMillis
                            if (pickingFromDate) {
                                onDateRangeChange(localMillis, uiState.dateToMillis)
                            } else {
                                onDateRangeChange(uiState.dateFromMillis, localMillis)
                            }
                        }
                        pickingFromDate = false
                        pickingToDate = false
                    }
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pickingFromDate = false
                        pickingToDate = false
                    }
                ) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DateFilterSectionCard(
    uiState: DreamStatisticsUiState,
    onPresetSelect: (StatsDatePreset) -> Unit,
    onPickFromClick: () -> Unit,
    onPickToClick: () -> Unit,
    onClearDateFilter: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_date_filter_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DateRange,
                        contentDescription = null,
                        tint = StarlightGold,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Filtro por fechas",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${uiState.report.totalDreams} sueños activos · sin borrados",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("stats_active_count_label")
                        )
                    }
                }

                if (uiState.hasDateFilter) {
                    TextButton(
                        onClick = onClearDateFilter,
                        modifier = Modifier.testTag("stats_clear_dates_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Limpiar")
                    }
                }
            }

            val presets = listOf(
                StatsDatePreset.ALL,
                StatsDatePreset.LAST_30_DAYS,
                StatsDatePreset.LAST_90_DAYS,
                StatsDatePreset.THIS_YEAR
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presets.forEach { preset ->
                    FilterChip(
                        selected = uiState.selectedPreset == preset,
                        onClick = { onPresetSelect(preset) },
                        label = { Text(preset.labelEs) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("stats_preset_${preset.name.lowercase()}")
                    )
                }
                if (uiState.selectedPreset == StatsDatePreset.CUSTOM) {
                    FilterChip(
                        selected = true,
                        onClick = onPickFromClick,
                        label = { Text(StatsDatePreset.CUSTOM.labelEs) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                        ),
                        modifier = Modifier.testTag("stats_preset_custom")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DateRangeButton(
                    label = "Desde",
                    value = uiState.dateFromMillis?.let { formatShortDate(it) } ?: "Inicio",
                    isSet = uiState.dateFromMillis != null,
                    onClick = onPickFromClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stats_date_from_button")
                )
                DateRangeButton(
                    label = "Hasta",
                    value = uiState.dateToMillis?.let { formatShortDate(it) } ?: "Hoy",
                    isSet = uiState.dateToMillis != null,
                    onClick = onPickToClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stats_date_to_button")
                )
            }
        }
    }
}

@Composable
private fun DateRangeButton(
    label: String,
    value: String,
    isSet: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSet) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            1.dp,
            if (isSet) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = if (isSet) LucidCyan else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatisticsSummarySection(uiState: DreamStatisticsUiState) {
    val report = uiState.report
    val spanish = remember { Locale.forLanguageTag("es-ES") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_summary_row"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            KpiStatTile(
                title = "Sueños registrados",
                value = report.totalDreams.toString(),
                subtitle = "${report.monthlyEvolution.size} meses con actividad",
                accent = MoonLavender,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("stats_kpi_total")
            )
            KpiStatTile(
                title = "Sueños lúcidos",
                value = report.lucidDreams.toString(),
                subtitle = "${report.lucidRatePercent.roundToInt()}% del periodo",
                accent = LucidCyan,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("stats_kpi_lucid")
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            KpiStatTile(
                title = "Claridad media",
                value = String.format(spanish, "%.1f/5", report.averageClarity),
                subtitle = "Intensidad ${String.format(spanish, "%.1f/5", report.averageIntensity)}",
                accent = StarlightGold,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("stats_kpi_clarity")
            )
            KpiStatTile(
                title = "Calidad de sueño",
                value = String.format(spanish, "%.1f/5", report.averageQuality),
                subtitle = "Descanso percibido",
                accent = SyncedEmerald,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("stats_kpi_quality")
            )
        }
    }
}

@Composable
private fun KpiStatTile(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = accent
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
private fun MonthlyEvolutionCard(
    points: List<MonthlyEvolutionPoint>
) {
    val maxTotal = remember(points) { (points.maxOfOrNull { it.totalCount } ?: 1).coerceAtLeast(1) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_monthly_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Timeline,
                        contentDescription = null,
                        tint = LucidCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Evolución por mes",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Volumen mensual y lucidez",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChartLegendDot(color = MoonLavender, label = "Total")
                    ChartLegendDot(color = LucidCyan, label = "Lúcidos")
                }
            }

            if (points.isNotEmpty()) {
                val outlineColor = MaterialTheme.colorScheme.outlineVariant
                val scrollState = rememberScrollState()
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val slotWidth = 62.dp
                    val naturalWidth = slotWidth * points.size
                    val chartWidth = if (naturalWidth > maxWidth) naturalWidth else maxWidth

                    Column(
                        modifier = Modifier
                            .horizontalScroll(scrollState)
                            .width(chartWidth)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            points.forEach { point ->
                                Text(
                                    text = point.totalCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.width(chartWidth / points.size)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                                .testTag("stats_monthly_chart")
                        ) {
                            val slotPx = size.width / points.size.toFloat()
                            val barWidth = (slotPx * 0.42f).coerceIn(14.dp.toPx(), 32.dp.toPx())
                            val topPadding = 8.dp.toPx()
                            val bottomPadding = 6.dp.toPx()
                            val usableHeight = (size.height - topPadding - bottomPadding).coerceAtLeast(12f)

                            // Subtle horizontal guidelines
                            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                            listOf(0f, 0.5f, 1f).forEach { ratio ->
                                val y = topPadding + usableHeight * ratio
                                drawLine(
                                    color = outlineColor.copy(alpha = 0.55f),
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = dashEffect
                                )
                            }

                            val lucidPath = Path()
                            points.forEachIndexed { idx, point ->
                                val centerX = slotPx * (idx + 0.5f)
                                val barFraction = point.totalCount.toFloat() / maxTotal.toFloat()
                                val barHeight = (usableHeight * barFraction).coerceAtLeast(6.dp.toPx())
                                val barTop = topPadding + usableHeight - barHeight

                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            MoonLavender,
                                            MoonLavender.copy(alpha = 0.48f)
                                        ),
                                        startY = barTop,
                                        endY = topPadding + usableHeight
                                    ),
                                    topLeft = Offset(centerX - barWidth / 2f, barTop),
                                    size = Size(barWidth, barHeight),
                                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                                )

                                if (point.lucidCount > 0) {
                                    val lucidFraction = point.lucidCount.toFloat() / maxTotal.toFloat()
                                    val lucidHeight = (usableHeight * lucidFraction).coerceAtLeast(4.dp.toPx())
                                    val lucidTop = topPadding + usableHeight - lucidHeight
                                    val innerWidth = (barWidth * 0.52f).coerceAtLeast(8.dp.toPx())
                                    drawRoundRect(
                                        color = LucidCyan,
                                        topLeft = Offset(centerX - innerWidth / 2f, lucidTop),
                                        size = Size(innerWidth, lucidHeight),
                                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                    )
                                }

                                val lucidY = topPadding + usableHeight -
                                    (usableHeight * (point.lucidCount.toFloat() / maxTotal.toFloat()))
                                if (idx == 0) {
                                    lucidPath.moveTo(centerX, lucidY)
                                } else {
                                    lucidPath.lineTo(centerX, lucidY)
                                }
                            }

                            if (points.size > 1) {
                                drawPath(
                                    path = lucidPath,
                                    color = StarlightGold.copy(alpha = 0.85f),
                                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                            points.forEachIndexed { idx, point ->
                                val centerX = slotPx * (idx + 0.5f)
                                val lucidY = topPadding + usableHeight -
                                    (usableHeight * (point.lucidCount.toFloat() / maxTotal.toFloat()))
                                drawCircle(
                                    color = StarlightGold,
                                    radius = 3.5.dp.toPx(),
                                    center = Offset(centerX, lucidY)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            points.forEach { point ->
                                Text(
                                    text = point.shortLabelEs,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(chartWidth / points.size)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                val spanish = remember { Locale.forLanguageTag("es-ES") }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    points.reversed().forEach { point ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics(mergeDescendants = true) {}
                                .testTag("stats_month_row_${point.year}_${point.month}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = point.labelEs,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Claridad ${String.format(spanish, "%.1f", point.averageClarity)} · Calidad ${String.format(spanish, "%.1f", point.averageQuality)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Text(
                                        text = "${point.totalCount} sueños",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MoonLavender,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (point.lucidCount > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = LucidCyan.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = "${point.lucidCount} lúc.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LucidCyan,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
}

@Composable
private fun ChartLegendDot(
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TopEmotionsCard(
    emotions: List<EmotionStatItem>,
    selectedRange: EmotionRangePreset = EmotionRangePreset.ALL,
    onRangeSelect: (EmotionRangePreset) -> Unit = {},
    onEmotionClick: (EmotionStatItem) -> Unit = {}
) {
    val maxCount = remember(emotions) { (emotions.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_emotions_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f)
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
                    imageVector = Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    tint = RecurrentViolet,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Emociones más frecuentes",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Toca una barra para filtrar tus sueños",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            EmotionRangeSelectorRow(
                selectedRange = selectedRange,
                onRangeSelect = onRangeSelect
            )

            if (emotions.isEmpty()) {
                Text(
                    text = "Todavía no hay emociones registradas en este rango de fechas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    emotions.take(8).forEachIndexed { index, item ->
                        val accent = when (index % 4) {
                            0 -> RecurrentViolet
                            1 -> LucidCyan
                            2 -> StarlightGold
                            else -> NightmareCoral
                        }
                        val tagSuffix = item.emotion?.name?.lowercase()
                            ?: "custom_${item.label.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"
                        StatFrequencyRow(
                            label = item.label,
                            count = item.count,
                            percentage = item.percentage,
                            fraction = item.count.toFloat() / maxCount.toFloat(),
                            accent = accent,
                            badgeLabel = if (item.customName != null) "Propia" else null,
                            badgeIcon = null,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onEmotionClick(item) }
                                .padding(vertical = 2.dp)
                                .testTag("stats_emotion_row_$tagSuffix")
                        )
                    }
                }
            }

            ChartHelpCaption(
                text = "Cómo leerla: ordena tus emociones según cuántos sueños las incluyen en el rango elegido. Un sueño puede tener varias emociones."
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopSymbolsCard(
    selectedFilter: StatsSymbolFilter,
    symbols: List<SymbolStatItem>,
    onFilterSelect: (StatsSymbolFilter) -> Unit,
    onSymbolClick: (SymbolStatItem) -> Unit = {}
) {
    val maxCount = remember(symbols) { (symbols.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_symbols_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f)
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
                    imageVector = Icons.Outlined.Psychology,
                    contentDescription = null,
                    tint = StarlightGold,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Símbolos más frecuentes",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Etiquetas, personas y lugares recurrentes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatsSymbolFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { onFilterSelect(filter) },
                        label = { Text(filter.labelEs) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier.testTag("stats_symbol_filter_${filter.name.lowercase()}")
                    )
                }
            }

            if (symbols.isEmpty()) {
                Text(
                    text = "No hay etiquetas, personas ni lugares registrados en esta selección.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    symbols.take(12).forEachIndexed { index, item ->
                        val (accent, icon) = when (item.category) {
                            SymbolCategory.TAG -> MoonLavender to Icons.AutoMirrored.Outlined.Label
                            SymbolCategory.PERSON -> LucidCyan to Icons.Outlined.PersonOutline
                            SymbolCategory.PLACE -> SyncedEmerald to Icons.Outlined.Place
                        }
                        val displayName = if (item.category == SymbolCategory.TAG) {
                            "#${item.name}"
                        } else {
                            item.name
                        }
                        StatFrequencyRow(
                            label = displayName,
                            count = item.count,
                            percentage = item.percentage,
                            fraction = item.count.toFloat() / maxCount.toFloat(),
                            accent = accent,
                            badgeLabel = item.category.labelEs,
                            badgeIcon = icon,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSymbolClick(item) }
                                .padding(vertical = 2.dp)
                                .testTag("stats_symbol_row_$index")
                        )
                    }
                }
            }

            ChartHelpCaption(
                text = "Cómo leerla: cuenta en cuántos sueños aparece cada etiqueta, persona o lugar. Filtra arriba y toca una fila para abrir esos sueños."
            )
        }
    }
}

@Composable
private fun StatFrequencyRow(
    label: String,
    count: Int,
    percentage: Float,
    fraction: Float,
    accent: Color,
    badgeLabel: String?,
    badgeIcon: ImageVector?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (badgeIcon != null) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (badgeLabel != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = "$count · ${percentage.roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = accent
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.05f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(99.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(accent.copy(alpha = 0.65f), accent)
                        )
                    )
            )
        }
    }
}

@Composable
private fun EmptyStatisticsCard(
    hasDateFilter: Boolean,
    onClearDateFilter: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_empty_state"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (hasDateFilter) Icons.Outlined.Insights else Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = StarlightGold,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = if (hasDateFilter) {
                    "Sin sueños en este rango"
                } else {
                    "Aún no hay datos para analizar"
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (hasDateFilter) {
                    "Prueba ampliando las fechas para descubrir tus emociones, símbolos y evolución mensual."
                } else {
                    "Registra sueños con emociones, etiquetas, personas o lugares para ver sus tendencias."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (hasDateFilter) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onClearDateFilter,
                    modifier = Modifier.testTag("stats_reset_empty_button")
                ) {
                    Text("Ver todas las fechas")
                }
            }
        }
    }
}
