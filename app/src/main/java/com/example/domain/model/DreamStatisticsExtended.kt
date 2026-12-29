package com.example.domain.model

import com.example.ui.util.DayKey
import com.example.ui.util.dayKeyFromMillis
import com.example.ui.util.endOfDayMillis
import com.example.ui.util.startOfDayMillis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

enum class StatisticsSection(
    val labelEs: String,
    val descriptionEs: String
) {
    RESUMEN("Resumen", "Panorama general, racha y evolución por mes y semana."),
    TIPOS("Tipos", "Distribución por tipo, calidad, claridad y calendario de calor."),
    EMOCIONES("Emociones", "Emociones frecuentes por rango y radar comparativo."),
    SIMBOLOS("Símbolos", "Etiquetas, personas y lugares que más se repiten."),
    LUCIDEZ("Lucidez", "Evolución de lucidez, pruebas de realidad y primera alarma."),
    MEDITACION("Meditación", "Minutos de meditación y constancia semanal."),
    SONIDOS("Sonidos", "Eventos detectados por el monitor de sonidos nocturnos.")
}

enum class QualityClarityMetric(val labelEs: String) {
    CALIDAD("Calidad"),
    CLARIDAD("Claridad"),
    AMBAS("Ambas")
}

enum class RadarComparisonMode(val labelEs: String) {
    EMOCIONES("Emociones"),
    TIPOS("Tipos")
}

data class StatsSeriesOption(
    val key: String,
    val label: String,
    val builtInType: DreamType? = null,
    val customColorHex: String? = null
) {
    companion object {
        const val KEY_TOTAL = "TOTAL"
        val TOTAL = StatsSeriesOption(key = KEY_TOTAL, label = "Total")
    }
}

enum class EmotionRangePreset(val labelEs: String, val days: Int?) {
    DAYS_7("7 días", 7),
    DAYS_30("30 días", 30),
    DAYS_90("90 días", 90),
    ALL("Todo", null)
}

data class WeeklyEvolutionPoint(
    val weekStartMillis: Long,
    val labelEs: String,
    val shortLabelEs: String,
    val totalCount: Int,
    val lucidCount: Int,
    val nightmareCount: Int,
    val averageClarity: Float,
    val averageQuality: Float,
    val countsByTypeKey: Map<String, Int> = emptyMap()
)

data class DreamTypeStatItem(
    val type: DreamType,
    val count: Int,
    val percentage: Float,
    val key: String = type.name,
    val label: String = type.labelEs,
    val customTypeName: String? = null,
    val customColorHex: String? = null
)

data class HeatmapDayCell(
    val dayKey: DayKey,
    val count: Int,
    val lucidCount: Int,
    val intensity: Int
)

data class RealityCheckDayStat(
    val dayKey: DayKey,
    val labelEs: String,
    val completedCount: Int,
    val attentiveCount: Int
)

data class MeditationWeekStat(
    val weekStartMillis: Long,
    val shortLabelEs: String,
    val totalMinutes: Float,
    val sessionCount: Int
)

data class LucidAlarmHourStat(
    val hourOfDay: Int,
    val labelEs: String,
    val totalNights: Int,
    val lucidCount: Int,
    val lucidRatePercent: Float
)

data class SleepSoundTypeStat(
    val category: SleepSoundCategory,
    val count: Int,
    val percentage: Float
)

data class DreamStatisticsExtendedReport(
    val base: DreamStatisticsReport = DreamStatisticsReport(),
    val hasSparseData: Boolean = false,
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val mostFrequentEmotion: EmotionStatItem? = null,
    val bestWeek: WeeklyEvolutionPoint? = null,
    val weeklyEvolution: List<WeeklyEvolutionPoint> = emptyList(),
    val dreamTypeDistribution: List<DreamTypeStatItem> = emptyList(),
    val availableSeries: List<StatsSeriesOption> = listOf(StatsSeriesOption.TOTAL),
    val heatmapDays: List<HeatmapDayCell> = emptyList(),
    val emotionBars: List<EmotionStatItem> = emptyList(),
    val realityChecksByDay: List<RealityCheckDayStat> = emptyList(),
    val meditationMinutesByWeek: List<MeditationWeekStat> = emptyList(),
    val lucidByFirstAlarmHour: List<LucidAlarmHourStat> = emptyList(),
    val sleepSoundsByType: List<SleepSoundTypeStat> = emptyList()
)

object SpanishStatsFormat {
    private val localeEs: Locale = Locale.forLanguageTag("es-ES")

    fun formatInt(value: Int): String =
        NumberFormat.getIntegerInstance(localeEs).format(value)

    fun formatDecimal(value: Float, decimals: Int = 1): String =
        String.format(localeEs, "%.${decimals}f", value)

    fun formatPercent(value: Float, decimals: Int = 0): String =
        "${formatDecimal(value, decimals)} %"
}

data class DreamStatisticsCacheKey(
    val dreamsSignature: Int,
    val customTypesSignature: Int,
    val dateFromMillis: Long?,
    val dateToMillis: Long?,
    val emotionRange: EmotionRangePreset,
    val referenceDayEpoch: Long,
    val rcSignature: Int,
    val meditationSignature: Int,
    val morningSignature: Int,
    val soundsSignature: Int
)

object DreamStatisticsExtendedCalculator {
    const val SPARSE_DATA_THRESHOLD = 10
    private const val DAY_MILLIS = 86_400_000L
    private const val HEATMAP_DAYS_COUNT = 84 // 12 weeks
    private const val MAX_CACHE_ENTRIES = 16

    private val spanishLocale: Locale = Locale.forLanguageTag("es-ES")
    private val shortMonthNamesEs = arrayOf(
        "ene", "feb", "mar", "abr", "may", "jun",
        "jul", "ago", "sep", "oct", "nov", "dic"
    )

    private val cacheLock = Any()
    private val reportCache = object : LinkedHashMap<DreamStatisticsCacheKey, DreamStatisticsExtendedReport>(
        MAX_CACHE_ENTRIES,
        0.75f,
        true
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<DreamStatisticsCacheKey, DreamStatisticsExtendedReport>?
        ): Boolean = size > MAX_CACHE_ENTRIES
    }

    var lastCacheHitForTest: Boolean = false
        private set

    fun clearCache() {
        synchronized(cacheLock) {
            reportCache.clear()
        }
    }

    fun calculate(
        dreams: List<Dream>,
        dateFromMillis: Long? = null,
        dateToMillis: Long? = null,
        emotionRange: EmotionRangePreset = EmotionRangePreset.ALL,
        referenceNowMillis: Long = System.currentTimeMillis(),
        realityCheckLogs: List<RealityCheckLog> = emptyList(),
        meditationSessions: List<MeditationSessionRecord> = emptyList(),
        lucidMorningRecords: List<LucidMorningRecord> = emptyList(),
        lucidNightConfig: LucidNightConfig = LucidNightConfig(),
        sleepSoundEvents: List<SleepSoundEvent> = emptyList(),
        customDreamTypes: List<CustomDreamType> = emptyList(),
        useCache: Boolean = true
    ): DreamStatisticsExtendedReport {
        val (from, to) = DreamStatisticsCalculator.normalizeRange(dateFromMillis, dateToMillis)
        val effectiveRefNow = to ?: referenceNowMillis
        val refDayEpoch = dayEpochFromMillis(effectiveRefNow)

        val key = DreamStatisticsCacheKey(
            dreamsSignature = computeDreamsSignature(dreams),
            customTypesSignature = customDreamTypes.hashCode() xor customDreamTypes.size,
            dateFromMillis = from,
            dateToMillis = to,
            emotionRange = emotionRange,
            referenceDayEpoch = refDayEpoch,
            rcSignature = realityCheckLogs.hashCode() xor realityCheckLogs.size,
            meditationSignature = meditationSessions.hashCode() xor meditationSessions.size,
            morningSignature = (lucidMorningRecords.hashCode() * 31) xor
                lucidNightConfig.firstDelayMinutes xor
                (lucidNightConfig.sleepLatencyMinutes shl 8),
            soundsSignature = sleepSoundEvents.hashCode() xor sleepSoundEvents.size
        )

        if (useCache) {
            synchronized(cacheLock) {
                reportCache[key]?.let { cached ->
                    lastCacheHitForTest = true
                    return cached
                }
            }
        }
        lastCacheHitForTest = false

        val activeDreamsAll = dreams.filter { !it.deleted }
        val filteredDreams = activeDreamsAll.filter { dream ->
            (from == null || dream.fechaHora >= from) &&
                (to == null || dream.fechaHora <= to)
        }

        val base = DreamStatisticsCalculator.calculate(
            dreams = activeDreamsAll,
            dateFromMillis = from,
            dateToMillis = to
        )

        val weeklyEvolution = computeWeeklyEvolution(filteredDreams)
        val dreamTypes = computeDreamTypeDistribution(filteredDreams, customDreamTypes)
        val availableSeries = buildList {
            add(StatsSeriesOption.TOTAL)
            dreamTypes.forEach { item ->
                add(
                    StatsSeriesOption(
                        key = item.key,
                        label = item.label,
                        builtInType = if (item.customTypeName == null) item.type else null,
                        customColorHex = item.customColorHex
                    )
                )
            }
        }
        val heatmap = computeHeatmap(filteredDreams, effectiveRefNow)
        val (currentStreak, longestStreak) = computeStreaks(activeDreamsAll, refDayEpoch)
        val emotionBars = computeEmotionBars(
            filteredDreams = filteredDreams,
            emotionRange = emotionRange,
            referenceNowMillis = effectiveRefNow
        )

        val rcStats = computeRealityChecksByDay(realityCheckLogs, from, to)
        val medStats = computeMeditationMinutesByWeek(meditationSessions, from, to)
        val alarmHourStats = computeLucidByFirstAlarmHour(
            dreams = filteredDreams,
            morningRecords = lucidMorningRecords,
            config = lucidNightConfig
        )
        val soundStats = computeSleepSoundsByType(sleepSoundEvents, from, to)

        val bestWeek = weeklyEvolution
            .maxWithOrNull(
                compareBy<WeeklyEvolutionPoint>(
                    { it.totalCount },
                    { it.lucidCount },
                    { it.weekStartMillis }
                )
            )

        val report = DreamStatisticsExtendedReport(
            base = base,
            hasSparseData = base.totalDreams in 1 until SPARSE_DATA_THRESHOLD,
            currentStreakDays = currentStreak,
            longestStreakDays = longestStreak,
            mostFrequentEmotion = base.topEmotions.firstOrNull(),
            bestWeek = bestWeek,
            weeklyEvolution = weeklyEvolution,
            dreamTypeDistribution = dreamTypes,
            availableSeries = availableSeries,
            heatmapDays = heatmap,
            emotionBars = emotionBars,
            realityChecksByDay = rcStats,
            meditationMinutesByWeek = medStats,
            lucidByFirstAlarmHour = alarmHourStats,
            sleepSoundsByType = soundStats
        )

        if (useCache) {
            synchronized(cacheLock) {
                reportCache[key] = report
            }
        }
        return report
    }

    private fun computeDreamsSignature(dreams: List<Dream>): Int {
        var acc = dreams.size
        for (d in dreams) {
            acc = 31 * acc + d.id.hashCode()
            acc = 31 * acc + (if (d.deleted) 1 else 0)
            acc = 31 * acc + d.updatedAt.hashCode()
            acc = 31 * acc + d.fechaHora.hashCode()
            acc = 31 * acc + d.tipo.ordinal
            acc = 31 * acc + d.customType.hashCode()
            acc = 31 * acc + d.claridad
            acc = 31 * acc + d.calidadSueno
            acc = 31 * acc + d.emociones.hashCode()
            acc = 31 * acc + d.customEmotions.hashCode()
            acc = 31 * acc + d.etiquetas.hashCode()
            acc = 31 * acc + d.personas.hashCode()
            acc = 31 * acc + d.lugares.hashCode()
        }
        return acc
    }

    private fun computeWeeklyEvolution(dreams: List<Dream>): List<WeeklyEvolutionPoint> {
        if (dreams.isEmpty()) return emptyList()
        val grouped = dreams.groupBy { weekStartMillis(it.fechaHora) }
        return grouped.entries
            .sortedBy { it.key }
            .map { (weekStart, weekDreams) ->
                val day = dayKeyFromMillis(weekStart)
                val shortLabel = "${day.day} ${shortMonthNamesEs[day.month.coerceIn(0, 11)]}"
                val byTypeKey = weekDreams.groupingBy { it.effectiveTypeKey() }.eachCount()
                WeeklyEvolutionPoint(
                    weekStartMillis = weekStart,
                    labelEs = "Semana del $shortLabel ${day.year}",
                    shortLabelEs = shortLabel,
                    totalCount = weekDreams.size,
                    lucidCount = weekDreams.count { !it.isCustomType() && it.tipo == DreamType.LUCIDO },
                    nightmareCount = weekDreams.count { !it.isCustomType() && it.tipo == DreamType.PESADILLA },
                    averageClarity = weekDreams.map { it.claridad }.average().toFloat(),
                    averageQuality = weekDreams.map { it.calidadSueno }.average().toFloat(),
                    countsByTypeKey = byTypeKey
                )
            }
    }

    private fun computeDreamTypeDistribution(
        dreams: List<Dream>,
        customDreamTypes: List<CustomDreamType> = emptyList()
    ): List<DreamTypeStatItem> {
        if (dreams.isEmpty()) return emptyList()
        val total = dreams.size.toFloat()
        val colorByCustomKey = customDreamTypes.associate {
            CustomDreamType.keyForName(it.name) to it.colorHex
        }
        val displayByCustomKey = HashMap<String, String>()
        val countsByKey = HashMap<String, Int>()
        for (dream in dreams) {
            val key = dream.effectiveTypeKey()
            countsByKey[key] = (countsByKey[key] ?: 0) + 1
            if (dream.isCustomType()) {
                displayByCustomKey.putIfAbsent(key, dream.customType.trim())
            }
        }
        return countsByKey.entries
            .map { (key, count) ->
                if (CustomDreamType.isCustomKey(key)) {
                    val label = displayByCustomKey[key]
                        ?: CustomDreamType.nameFromKey(key).orEmpty()
                    DreamTypeStatItem(
                        type = DreamType.NORMAL,
                        count = count,
                        percentage = (count * 100f) / total,
                        key = key,
                        label = label,
                        customTypeName = label,
                        customColorHex = colorByCustomKey[key] ?: CustomDreamType.DEFAULT_COLOR_HEX
                    )
                } else {
                    val builtIn = DreamType.entries.firstOrNull { it.name == key } ?: DreamType.NORMAL
                    DreamTypeStatItem(
                        type = builtIn,
                        count = count,
                        percentage = (count * 100f) / total,
                        key = builtIn.name,
                        label = builtIn.labelEs
                    )
                }
            }
            .sortedWith(
                compareByDescending<DreamTypeStatItem> { it.count }
                    .thenBy { it.label.lowercase(spanishLocale) }
            )
    }

    private fun computeHeatmap(
        dreams: List<Dream>,
        referenceNowMillis: Long
    ): List<HeatmapDayCell> {
        if (dreams.isEmpty()) return emptyList()
        val byDay = dreams.groupBy { dayKeyFromMillis(it.fechaHora) }
        val maxCount = byDay.values.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1

        val cal = Calendar.getInstance().apply {
            timeInMillis = startOfDayMillis(referenceNowMillis)
            add(Calendar.DAY_OF_YEAR, -(HEATMAP_DAYS_COUNT - 1))
        }
        val cells = ArrayList<HeatmapDayCell>(HEATMAP_DAYS_COUNT)
        repeat(HEATMAP_DAYS_COUNT) {
            val dk = DayKey(
                year = cal.get(Calendar.YEAR),
                month = cal.get(Calendar.MONTH),
                day = cal.get(Calendar.DAY_OF_MONTH)
            )
            val dayDreams = byDay[dk].orEmpty()
            val count = dayDreams.size
            val intensity = when {
                count == 0 -> 0
                count >= maxCount && maxCount >= 3 -> 4
                count.toFloat() / maxCount.toFloat() >= 0.66f -> 3
                count.toFloat() / maxCount.toFloat() >= 0.33f -> 2
                else -> 1
            }
            cells.add(
                HeatmapDayCell(
                    dayKey = dk,
                    count = count,
                    lucidCount = dayDreams.count { !it.isCustomType() && it.tipo == DreamType.LUCIDO },
                    intensity = intensity
                )
            )
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cells
    }

    private fun computeStreaks(
        activeDreams: List<Dream>,
        referenceDayEpoch: Long
    ): Pair<Int, Int> {
        if (activeDreams.isEmpty()) return 0 to 0
        val dayEpochs = activeDreams.map { dayEpochFromMillis(it.fechaHora) }.toSortedSet()

        // Longest streak across all recorded days
        var longest = 0
        var run = 0
        var prev: Long? = null
        for (epoch in dayEpochs) {
            run = if (prev != null && epoch == prev + 1L) run + 1 else 1
            if (run > longest) longest = run
            prev = epoch
        }

        // Current streak anchored at referenceDayEpoch or the day right before
        val startEpoch = when {
            referenceDayEpoch in dayEpochs -> referenceDayEpoch
            (referenceDayEpoch - 1L) in dayEpochs -> referenceDayEpoch - 1L
            else -> return 0 to longest
        }
        var current = 0
        var cursor = startEpoch
        while (cursor in dayEpochs) {
            current++
            cursor--
        }
        return current to longest
    }

    private fun computeEmotionBars(
        filteredDreams: List<Dream>,
        emotionRange: EmotionRangePreset,
        referenceNowMillis: Long
    ): List<EmotionStatItem> {
        val scoped = if (emotionRange.days == null) {
            filteredDreams
        } else {
            val cutoff = Calendar.getInstance().apply {
                timeInMillis = startOfDayMillis(referenceNowMillis)
                add(Calendar.DAY_OF_YEAR, -(emotionRange.days - 1))
            }.timeInMillis
            val endCutoff = endOfDayMillis(referenceNowMillis)
            filteredDreams.filter { it.fechaHora in cutoff..endCutoff }
        }
        if (scoped.isEmpty()) return emptyList()
        return DreamStatisticsCalculator.calculate(scoped).topEmotions
    }

    private fun computeRealityChecksByDay(
        logs: List<RealityCheckLog>,
        from: Long?,
        to: Long?
    ): List<RealityCheckDayStat> {
        val completed = logs.filter { log ->
            log.completed &&
                (from == null || log.respondedAtMillis >= from) &&
                (to == null || log.respondedAtMillis <= to)
        }
        if (completed.isEmpty()) return emptyList()
        return completed
            .groupBy { dayKeyFromMillis(it.respondedAtMillis) }
            .entries
            .sortedWith(compareBy<Map.Entry<DayKey, List<RealityCheckLog>>>({ it.key.year }, { it.key.month }, { it.key.day }))
            .map { (dk, dayLogs) ->
                RealityCheckDayStat(
                    dayKey = dk,
                    labelEs = "${dk.day} ${shortMonthNamesEs[dk.month.coerceIn(0, 11)]}",
                    completedCount = dayLogs.size,
                    attentiveCount = dayLogs.count { it.awareness == RealityCheckAwareness.ATTENTIVE }
                )
            }
    }

    private fun computeMeditationMinutesByWeek(
        sessions: List<MeditationSessionRecord>,
        from: Long?,
        to: Long?
    ): List<MeditationWeekStat> {
        val active = sessions.filter { s ->
            !s.deleted && s.completedSeconds > 0 &&
                (from == null || s.completedAtMillis >= from) &&
                (to == null || s.completedAtMillis <= to)
        }
        if (active.isEmpty()) return emptyList()
        return active
            .groupBy { weekStartMillis(it.completedAtMillis) }
            .entries
            .sortedBy { it.key }
            .map { (weekStart, weekSessions) ->
                val dk = dayKeyFromMillis(weekStart)
                MeditationWeekStat(
                    weekStartMillis = weekStart,
                    shortLabelEs = "${dk.day} ${shortMonthNamesEs[dk.month.coerceIn(0, 11)]}",
                    totalMinutes = weekSessions.sumOf { it.completedSeconds }.toFloat() / 60f,
                    sessionCount = weekSessions.size
                )
            }
    }

    private fun computeLucidByFirstAlarmHour(
        dreams: List<Dream>,
        morningRecords: List<LucidMorningRecord>,
        config: LucidNightConfig
    ): List<LucidAlarmHourStat> {
        if (morningRecords.isEmpty() || dreams.isEmpty()) return emptyList()

        val firstAlarmOffsetMillis = (config.sleepLatencyMinutes + config.firstDelayMinutes)
            .coerceAtLeast(30) * 60_000L

        val hourTotals = HashMap<Int, Int>()
        val hourLucids = HashMap<Int, Int>()
        val cal = Calendar.getInstance()

        morningRecords.forEach { record ->
            val firstAlarmMillis = if (record.nightStartMillis > 0L) {
                record.nightStartMillis + firstAlarmOffsetMillis
            } else {
                record.recordedAtMillis
            }
            cal.timeInMillis = firstAlarmMillis
            val hour = cal.get(Calendar.HOUR_OF_DAY)

            val nightDreams = dreams.filter { dream ->
                val windowStart = record.nightStartMillis.takeIf { it > 0L }
                    ?: (record.recordedAtMillis - 12L * 3_600_000L)
                val windowEnd = record.recordedAtMillis + 6L * 3_600_000L
                dream.fechaHora in windowStart..windowEnd ||
                    abs(dream.fechaHora - record.recordedAtMillis) <= 6L * 3_600_000L
            }
            if (nightDreams.isNotEmpty()) {
                hourTotals[hour] = (hourTotals[hour] ?: 0) + nightDreams.size
                val lucidInNight = nightDreams.count { !it.isCustomType() && it.tipo == DreamType.LUCIDO }
                hourLucids[hour] = (hourLucids[hour] ?: 0) + lucidInNight
            }
        }

        return hourTotals.entries
            .sortedBy { it.key }
            .map { (hour, total) ->
                val lucids = hourLucids[hour] ?: 0
                LucidAlarmHourStat(
                    hourOfDay = hour,
                    labelEs = String.format(spanishLocale, "%02d h", hour),
                    totalNights = total,
                    lucidCount = lucids,
                    lucidRatePercent = (lucids * 100f) / total.coerceAtLeast(1).toFloat()
                )
            }
    }

    private fun computeSleepSoundsByType(
        events: List<SleepSoundEvent>,
        from: Long?,
        to: Long?
    ): List<SleepSoundTypeStat> {
        val filtered = events.filter { ev ->
            (from == null || ev.recordedAtMillis >= from) &&
                (to == null || ev.recordedAtMillis <= to)
        }
        if (filtered.isEmpty()) return emptyList()
        val total = filtered.size.toFloat()
        return SleepSoundCategory.entries
            .mapNotNull { cat ->
                val count = filtered.count { it.category == cat }
                if (count > 0) {
                    SleepSoundTypeStat(
                        category = cat,
                        count = count,
                        percentage = (count * 100f) / total
                    )
                } else {
                    null
                }
            }
            .sortedByDescending { it.count }
    }

    fun weekStartMillis(timestampMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            timeInMillis = startOfDayMillis(timestampMillis)
            val dow = get(Calendar.DAY_OF_WEEK)
            val offset = (dow - Calendar.MONDAY + 7) % 7
            add(Calendar.DAY_OF_YEAR, -offset)
        }
        return cal.timeInMillis
    }

    private fun dayEpochFromMillis(timestampMillis: Long): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = startOfDayMillis(timestampMillis) }
        val offset = cal.get(Calendar.ZONE_OFFSET) + cal.get(Calendar.DST_OFFSET)
        return Math.floorDiv(cal.timeInMillis + offset, DAY_MILLIS)
    }
}

data class ExternalDreamListFilter(
    val type: DreamType? = null,
    val customType: String? = null,
    val emotion: DreamEmotion? = null,
    val customEmotion: String? = null,
    val tag: String? = null,
    val person: String? = null,
    val place: String? = null,
    val dateFromMillis: Long? = null,
    val dateToMillis: Long? = null
)

object SharedDreamFilterBridge {
    private val _pendingFilter = MutableStateFlow<ExternalDreamListFilter?>(null)
    val pendingFilter: StateFlow<ExternalDreamListFilter?> = _pendingFilter.asStateFlow()

    fun publish(filter: ExternalDreamListFilter) {
        _pendingFilter.value = filter
    }

    fun consume(): ExternalDreamListFilter? {
        val current = _pendingFilter.value
        _pendingFilter.value = null
        return current
    }
}
