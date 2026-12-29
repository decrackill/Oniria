package com.example.domain.model

import com.example.ui.util.dayKeyFromMillis
import java.util.Calendar
import java.util.Locale

enum class MeditationTab(val labelEs: String, val descriptionEs: String) {
    PRACTICE(
        labelEs = "Práctica",
        descriptionEs = "Elige un ejercicio, duración y guía de voz para relajarte antes de dormir."
    ),
    SOUNDS(
        labelEs = "Sonidos",
        descriptionEs = "Ambientes, frecuencias, instrumentos y binaurales sintetizados sin conexión."
    ),
    MIX(
        labelEs = "Mezcla",
        descriptionEs = "Ajusta el volumen de cada capa, entrada/salida suave y temporizador."
    ),
    HISTORY(
        labelEs = "Historial",
        descriptionEs = "Tu racha, minutos practicados y evolución semanal de meditaciones."
    )
}

enum class MeditationSoundSection(val labelEs: String, val subtitleEs: String) {
    AMBIENTS(
        labelEs = "Ambientes",
        subtitleEs = "Lluvia, olas, cuenco armónico y campana silenciosa."
    ),
    THIRD_EYE(
        labelEs = "Tercer ojo",
        subtitleEs = "Frecuencias contemplativas (221,23 a 963 Hz) y cuenco de cristal."
    ),
    DEEP_MEDITATION(
        labelEs = "Meditación profunda",
        subtitleEs = "Tonos graves, cuencos tibetanos, gong suave y zumbido Om."
    ),
    VISUALIZATION(
        labelEs = "Visualización",
        subtitleEs = "Tambor lento (4 golpes/s), campanillas de viento y atmósfera etérea."
    ),
    BINAURALS(
        labelEs = "Binaurales",
        subtitleEs = "Pulsos estéreo sobre portadora de 200 Hz (requieren audífonos)."
    )
}

data class SoundLibraryItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val section: MeditationSoundSection,
    val whatIsEs: String,
    val usedForEs: String,
    val evidenceEs: String,
    val isBinaural: Boolean = false,
    val ambient: AmbientSoundscape? = null,
    val frequency: ThirdEyeFrequency? = null
)

object MeditationSoundLibrary {
    private val esLocale: Locale = Locale.forLanguageTag("es-ES")

    fun allItems(): List<SoundLibraryItem> {
        val ambientItems = AmbientSoundscape.entries.map { amb ->
            val (whatIs, usedFor, evidence) = when (amb) {
                AmbientSoundscape.SOFT_RAIN -> Triple(
                    "Lluvia continua suave sintetizada sin conexión mediante filtrado acústico.",
                    "Crear un fondo estable y acogedor para descansar o respirar lento, según la tradición contemplativa.",
                    "Puede ayudar a enmascarar ruidos externos y favorecer la relajación subjetiva, sin evidencia sólida de efectos clínicos específicos."
                )
                AmbientSoundscape.NIGHT_WAVES -> Triple(
                    "Oleaje nocturno lento y cíclico generado de forma procedimental en el celular.",
                    "Acompañar la respiración profunda y la transición tranquila al descanso, según la tradición.",
                    "Resulta agradable como sonido ambiental para relajarse, sin evidencia sólida de efectos fisiológicos exclusivos."
                )
                AmbientSoundscape.LUNAR_HUM -> Triple(
                    "Bordón armónico grave muy tenue inspirado en un cuenco resonante.",
                    "Sostener un punto de escucha constante durante la meditación nocturna, según la tradición.",
                    "Actúa como fondo sereno; sin evidencia sólida de propiedades terapéuticas específicas."
                )
                AmbientSoundscape.SILENCE -> Triple(
                    "Sesión sin fondo continuo: suena solo una campana suave al comenzar y al cerrar.",
                    "Meditar en silencio o enfocarse únicamente en la respiración, según la tradición.",
                    "El silencio favorece la atención interior cómoda, sin evidencia sólida de efectos específicos."
                )
            }
            SoundLibraryItem(
                id = "ambient_${amb.name.lowercase()}",
                title = amb.labelEs,
                subtitle = amb.descriptionEs,
                section = MeditationSoundSection.AMBIENTS,
                whatIsEs = whatIs,
                usedForEs = usedFor,
                evidenceEs = evidence,
                ambient = amb
            )
        }

        val freqItems = ThirdEyeFrequency.entries
            .filter { it != ThirdEyeFrequency.SILENCE }
            .map { freq ->
                val section = when {
                    freq.category == ThirdEyeFrequencyCategory.BINAURAL -> MeditationSoundSection.BINAURALS
                    freq.soundGroup == MeditationSoundGroup.THIRD_EYE -> MeditationSoundSection.THIRD_EYE
                    freq.soundGroup == MeditationSoundGroup.DEEP_MEDITATION -> MeditationSoundSection.DEEP_MEDITATION
                    else -> MeditationSoundSection.VISUALIZATION
                }
                val subtitle = when (freq.category) {
                    ThirdEyeFrequencyCategory.BINAURAL ->
                        "Batimiento ${freq.beatHz.toString().replace('.', ',')} Hz · Portadora ${freq.baseHz.toInt()} Hz"
                    ThirdEyeFrequencyCategory.PURE_TONE -> "Tono continuo generado en la app"
                    ThirdEyeFrequencyCategory.INSTRUMENT_SYNTH -> "Instrumento sintetizado sin conexión"
                    ThirdEyeFrequencyCategory.SILENCE -> "Solo campana"
                }
                SoundLibraryItem(
                    id = "freq_${freq.name.lowercase()}",
                    title = freq.labelEs,
                    subtitle = subtitle,
                    section = section,
                    whatIsEs = freq.whatIsEs,
                    usedForEs = freq.usedForEs,
                    evidenceEs = freq.evidenceEs,
                    isBinaural = freq.requiresHeadphones,
                    frequency = freq
                )
            }

        return ambientItems + freqItems
    }

    fun filterItems(
        items: List<SoundLibraryItem>,
        query: String,
        favoritesOnly: Boolean,
        favoriteIds: Set<String>
    ): List<SoundLibraryItem> {
        val q = query.trim().lowercase(esLocale)
        return items.filter { item ->
            val matchesFav = !favoritesOnly || item.id in favoriteIds
            val matchesQuery = q.isEmpty() ||
                item.title.lowercase(esLocale).contains(q) ||
                item.subtitle.lowercase(esLocale).contains(q) ||
                item.section.labelEs.lowercase(esLocale).contains(q)
            matchesFav && matchesQuery
        }
    }

    fun ambientToBackdropMix(ambient: AmbientSoundscape): ThirdEyeBackdropMix = when (ambient) {
        AmbientSoundscape.SOFT_RAIN -> ThirdEyeBackdropMix.SOFT_RAIN
        AmbientSoundscape.NIGHT_WAVES -> ThirdEyeBackdropMix.NIGHT_WAVES
        AmbientSoundscape.LUNAR_HUM, AmbientSoundscape.SILENCE -> ThirdEyeBackdropMix.NONE
    }

    fun itemForFrequency(freq: ThirdEyeFrequency): SoundLibraryItem? =
        allItems().firstOrNull { it.frequency == freq }
}

data class MeditationWeeklyBar(
    val labelEs: String,
    val minutes: Float,
    val sessionsCount: Int
)

data class MeditationModeBar(
    val mode: MeditationMode,
    val count: Int,
    val minutes: Float
)

data class MeditationHistoryCharts(
    val weeklyMinutes: List<MeditationWeeklyBar> = emptyList(),
    val byMode: List<MeditationModeBar> = emptyList()
)

object MeditationHistoryChartCalculator {
    private val shortMonths = arrayOf(
        "ene", "feb", "mar", "abr", "may", "jun",
        "jul", "ago", "sep", "oct", "nov", "dic"
    )

    fun calculate(sessions: List<MeditationSessionRecord>): MeditationHistoryCharts {
        val active = sessions.filter { !it.deleted && it.completedSeconds > 0 }
        if (active.isEmpty()) return MeditationHistoryCharts()

        val weeklyMap = active.groupBy { record ->
            val cal = Calendar.getInstance().apply {
                firstDayOfWeek = Calendar.MONDAY
                timeInMillis = record.completedAtMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                val dow = get(Calendar.DAY_OF_WEEK)
                val offset = (dow - Calendar.MONDAY + 7) % 7
                add(Calendar.DAY_OF_YEAR, -offset)
            }
            cal.timeInMillis
        }

        val weeklyBars = weeklyMap.entries
            .sortedBy { it.key }
            .takeLast(8)
            .map { (weekStart, records) ->
                val dk = dayKeyFromMillis(weekStart)
                MeditationWeeklyBar(
                    labelEs = "${dk.day} ${shortMonths[dk.month.coerceIn(0, 11)]}",
                    minutes = records.sumOf { it.completedSeconds }.toFloat() / 60f,
                    sessionsCount = records.size
                )
            }

        val byMode = MeditationMode.entries
            .mapNotNull { mode ->
                val matching = active.filter { it.mode == mode }
                if (matching.isEmpty()) null else MeditationModeBar(
                    mode = mode,
                    count = matching.size,
                    minutes = matching.sumOf { it.completedSeconds }.toFloat() / 60f
                )
            }
            .sortedByDescending { it.minutes }

        return MeditationHistoryCharts(
            weeklyMinutes = weeklyBars,
            byMode = byMode
        )
    }
}
