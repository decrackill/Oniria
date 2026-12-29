package com.example.domain.model

import com.example.ui.util.dayKeyFromMillis
import com.example.ui.util.endOfDayMillis
import com.example.ui.util.formatMonthYearEs
import com.example.ui.util.formatShortMonthYearEs
import com.example.ui.util.startOfDayMillis
import java.util.Locale

enum class SymbolCategory(val labelEs: String) {
    TAG("Etiqueta"),
    PERSON("Persona"),
    PLACE("Lugar")
}

enum class StatsSymbolFilter(val labelEs: String) {
    ALL("Todos"),
    TAGS("Etiquetas"),
    PEOPLE("Personas"),
    PLACES("Lugares")
}

enum class StatsDatePreset(val labelEs: String) {
    ALL("Todo"),
    LAST_7_DAYS("7 días"),
    LAST_30_DAYS("30 días"),
    LAST_90_DAYS("90 días"),
    THIS_YEAR("Este año"),
    CUSTOM("Personalizado")
}

data class EmotionStatItem(
    val emotion: DreamEmotion?,
    val customName: String? = null,
    val label: String = emotion?.labelEs ?: customName.orEmpty(),
    val count: Int,
    val percentage: Float
)

data class SymbolStatItem(
    val name: String,
    val category: SymbolCategory,
    val count: Int,
    val percentage: Float
)

data class MonthlyEvolutionPoint(
    val year: Int,
    val month: Int,
    val labelEs: String,
    val shortLabelEs: String,
    val totalCount: Int,
    val lucidCount: Int,
    val nightmareCount: Int,
    val averageClarity: Float,
    val averageQuality: Float,
    val countsByTypeKey: Map<String, Int> = emptyMap()
)

data class DreamStatisticsReport(
    val totalDreams: Int = 0,
    val lucidDreams: Int = 0,
    val lucidRatePercent: Float = 0f,
    val averageClarity: Float = 0f,
    val averageIntensity: Float = 0f,
    val averageQuality: Float = 0f,
    val topEmotions: List<EmotionStatItem> = emptyList(),
    val topSymbols: List<SymbolStatItem> = emptyList(),
    val topTags: List<SymbolStatItem> = emptyList(),
    val topPeople: List<SymbolStatItem> = emptyList(),
    val topPlaces: List<SymbolStatItem> = emptyList(),
    val monthlyEvolution: List<MonthlyEvolutionPoint> = emptyList()
)

object DreamStatisticsCalculator {

    private val spanishLocale = Locale("es", "ES")

    fun normalizeRange(dateFromMillis: Long?, dateToMillis: Long?): Pair<Long?, Long?> {
        val rawFrom = dateFromMillis?.let { startOfDayMillis(it) }
        val rawTo = dateToMillis?.let { endOfDayMillis(it) }
        return if (rawFrom != null && rawTo != null && rawFrom > rawTo) {
            startOfDayMillis(rawTo) to endOfDayMillis(rawFrom)
        } else {
            rawFrom to rawTo
        }
    }

    fun calculate(
        dreams: List<Dream>,
        dateFromMillis: Long? = null,
        dateToMillis: Long? = null
    ): DreamStatisticsReport {
        val (from, to) = normalizeRange(dateFromMillis, dateToMillis)

        // Never include soft-deleted dreams
        val filtered = dreams.filter { dream ->
            !dream.deleted &&
                (from == null || dream.fechaHora >= from) &&
                (to == null || dream.fechaHora <= to)
        }

        if (filtered.isEmpty()) {
            return DreamStatisticsReport()
        }

        val total = filtered.size
        val lucidCount = filtered.count { !it.isCustomType() && it.tipo == DreamType.LUCIDO }
        val lucidRate = (lucidCount * 100f) / total.toFloat()
        val avgClarity = filtered.map { it.claridad }.average().toFloat()
        val avgIntensity = filtered.map { it.intensidad }.average().toFloat()
        val avgQuality = filtered.map { it.calidadSueno }.average().toFloat()

        // Frequent emotions (built-in + custom emotions)
        val emotionCounts = HashMap<DreamEmotion, Int>()
        val customEmotionCounts = HashMap<String, Int>()
        val customEmotionLabels = HashMap<String, String>()

        for (dream in filtered) {
            for (emotion in dream.emociones.distinct()) {
                emotionCounts[emotion] = (emotionCounts[emotion] ?: 0) + 1
            }
            val seenCustom = HashSet<String>()
            for (rawCustom in dream.customEmotions) {
                val clean = rawCustom.trim()
                if (clean.isEmpty()) continue
                val normKey = clean.lowercase(spanishLocale)
                if (!seenCustom.add(normKey)) continue
                customEmotionCounts[normKey] = (customEmotionCounts[normKey] ?: 0) + 1
                customEmotionLabels.putIfAbsent(normKey, clean)
            }
        }
        val builtInItems = emotionCounts.entries.map { (emotion, count) ->
            EmotionStatItem(
                emotion = emotion,
                customName = null,
                label = emotion.labelEs,
                count = count,
                percentage = (count * 100f) / total.toFloat()
            )
        }
        val customItems = customEmotionCounts.entries.map { (key, count) ->
            val label = customEmotionLabels[key] ?: key
            EmotionStatItem(
                emotion = null,
                customName = label,
                label = label,
                count = count,
                percentage = (count * 100f) / total.toFloat()
            )
        }
        val topEmotions = (builtInItems + customItems)
            .sortedWith(
                compareByDescending<EmotionStatItem> { it.count }
                    .thenBy { it.label.lowercase(spanishLocale) }
            )

        // Frequent symbols: tags, people, places (case-insensitive normalization, distinct per dream)
        val topTags = countSymbols(
            dreams = filtered,
            category = SymbolCategory.TAG,
            extractor = { it.etiquetas }
        )
        val topPeople = countSymbols(
            dreams = filtered,
            category = SymbolCategory.PERSON,
            extractor = { it.personas }
        )
        val topPlaces = countSymbols(
            dreams = filtered,
            category = SymbolCategory.PLACE,
            extractor = { it.lugares }
        )
        val topSymbols = (topTags + topPeople + topPlaces)
            .sortedWith(
                compareByDescending<SymbolStatItem> { it.count }
                    .thenBy { it.category.ordinal }
                    .thenBy { it.name.lowercase(spanishLocale) }
            )

        // Monthly evolution sorted chronologically from oldest to newest
        val groupedByMonth = filtered.groupBy { dream ->
            val key = dayKeyFromMillis(dream.fechaHora)
            key.year to key.month
        }
        val monthlyEvolution = groupedByMonth.entries
            .sortedWith(compareBy<Map.Entry<Pair<Int, Int>, List<Dream>>> { it.key.first }.thenBy { it.key.second })
            .map { (ym, monthDreams) ->
                val (year, month) = ym
                val byTypeKey = monthDreams.groupingBy { it.effectiveTypeKey() }.eachCount()
                MonthlyEvolutionPoint(
                    year = year,
                    month = month,
                    labelEs = formatMonthYearEs(year, month),
                    shortLabelEs = formatShortMonthYearEs(year, month),
                    totalCount = monthDreams.size,
                    lucidCount = monthDreams.count { !it.isCustomType() && it.tipo == DreamType.LUCIDO },
                    nightmareCount = monthDreams.count { !it.isCustomType() && it.tipo == DreamType.PESADILLA },
                    averageClarity = monthDreams.map { it.claridad }.average().toFloat(),
                    averageQuality = monthDreams.map { it.calidadSueno }.average().toFloat(),
                    countsByTypeKey = byTypeKey
                )
            }

        return DreamStatisticsReport(
            totalDreams = total,
            lucidDreams = lucidCount,
            lucidRatePercent = lucidRate,
            averageClarity = avgClarity,
            averageIntensity = avgIntensity,
            averageQuality = avgQuality,
            topEmotions = topEmotions,
            topSymbols = topSymbols,
            topTags = topTags,
            topPeople = topPeople,
            topPlaces = topPlaces,
            monthlyEvolution = monthlyEvolution
        )
    }

    private fun countSymbols(
        dreams: List<Dream>,
        category: SymbolCategory,
        extractor: (Dream) -> List<String>
    ): List<SymbolStatItem> {
        val total = dreams.size
        if (total == 0) return emptyList()

        val counts = HashMap<String, Int>()
        val displayLabels = HashMap<String, String>()

        for (dream in dreams) {
            val seenInDream = HashSet<String>()
            for (raw in extractor(dream)) {
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) continue
                val normalized = trimmed.lowercase(spanishLocale)
                if (!seenInDream.add(normalized)) continue
                counts[normalized] = (counts[normalized] ?: 0) + 1
                displayLabels.putIfAbsent(normalized, trimmed)
            }
        }

        return counts.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenBy { it.key }
            )
            .map { (key, count) ->
                SymbolStatItem(
                    name = displayLabels[key] ?: key,
                    category = category,
                    count = count,
                    percentage = (count * 100f) / total.toFloat()
                )
            }
    }
}
