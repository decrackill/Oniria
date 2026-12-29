package com.example.domain.model

import com.example.domain.model.SyncStatus
import com.example.ui.util.dayKeyFromMillis
import java.util.Calendar
import java.util.UUID

enum class MeditationMode(
    val titleEs: String,
    val shortTitleEs: String,
    val subtitleEs: String,
    val isBreathingMode: Boolean
) {
    BREATHING_4_6(
        titleEs = "Respiración 4-6",
        shortTitleEs = "4-6",
        subtitleEs = "Inhala 4 s y exhala 6 s para activar la calma nocturna.",
        isBreathingMode = true
    ),
    BREATHING_BOX(
        titleEs = "Respiración cuadrada",
        shortTitleEs = "4-4-4-4",
        subtitleEs = "Ritmo 4-4-4-4 para aquietar pensamientos antes de dormir.",
        isBreathingMode = true
    ),
    BODY_SCAN(
        titleEs = "Escaneo corporal",
        shortTitleEs = "Cuerpo",
        subtitleEs = "Relajación guiada paso a paso de cabeza a pies.",
        isBreathingMode = false
    ),
    SLEEP_VISUALIZATION(
        titleEs = "Visualización nocturna",
        shortTitleEs = "Visualización",
        subtitleEs = "Imágenes serenas por pasos para soltar el día y descansar.",
        isBreathingMode = false
    ),
    THIRD_EYE(
        titleEs = "Tercer ojo",
        shortTitleEs = "Tercer ojo",
        subtitleEs = "Atención suave en el entrecejo con visualización índigo, tonos o binaurales.",
        isBreathingMode = false
    )
}

enum class ThirdEyeFrequencyCategory {
    SILENCE,
    PURE_TONE,
    BINAURAL,
    INSTRUMENT_SYNTH
}

enum class MeditationSoundGroup(
    val titleEs: String,
    val subtitleEs: String
) {
    NONE(
        titleEs = "Base silenciosa",
        subtitleEs = "Solo campana de inicio/cierre, o únicamente la mezcla de lluvia u olas."
    ),
    THIRD_EYE(
        titleEs = "Tercer ojo",
        subtitleEs = "Frecuencias contemplativas (221,23 a 963 Hz) y cuenco de cristal."
    ),
    DEEP_MEDITATION(
        titleEs = "Meditación profunda",
        subtitleEs = "Tonos graves, binaurales sobre 200 Hz, cuencos, gong suave y zumbido Om."
    ),
    VISUALIZATION(
        titleEs = "Visualización",
        subtitleEs = "Pulso constante (4 golpes/s), campanillas de viento y atmósfera etérea."
    )
}

enum class ThirdEyeFrequency(
    val labelEs: String,
    val shortChipEs: String,
    val category: ThirdEyeFrequencyCategory,
    val soundGroup: MeditationSoundGroup,
    val baseHz: Double,
    val beatHz: Double,
    val whatIsEs: String,
    val usedForEs: String,
    val evidenceEs: String
) {
    SILENCE(
        labelEs = "Sin tono (solo campana)",
        shortChipEs = "Sin tono",
        category = ThirdEyeFrequencyCategory.SILENCE,
        soundGroup = MeditationSoundGroup.NONE,
        baseHz = 0.0,
        beatHz = 0.0,
        whatIsEs = "Sesión sin tonos ni instrumentos: suena solo la campana al iniciar y terminar (o lluvia/olas si activas el mezclador).",
        usedForEs = "Practicar respiración o quietud silenciosa, según la tradición contemplativa.",
        evidenceEs = "El silencio o un ruido ambiental suave resultan cómodos para descansar, sin evidencia sólida de efectos específicos."
    ),

    // --- Tercer ojo ---
    TONE_VENUS_221_23(
        labelEs = "221,23 Hz · Tono de Venus",
        shortChipEs = "221,23 Hz · Venus",
        category = ThirdEyeFrequencyCategory.PURE_TONE,
        soundGroup = MeditationSoundGroup.THIRD_EYE,
        baseHz = 221.23,
        beatHz = 0.0,
        whatIsEs = "Tono sinusoidal continuo de 221,23 Hz calculado por reducción de octava del ciclo orbital de Venus.",
        usedForEs = "Atención suave en el entrecejo, contemplación serena e introspección simbólica, según la tradición.",
        evidenceEs = "Sin evidencia sólida que respalde propiedades neurofisiológicas o perceptivas específicas de los 221,23 Hz."
    ),
    TONE_852(
        labelEs = "Tono 852 Hz",
        shortChipEs = "852 Hz",
        category = ThirdEyeFrequencyCategory.PURE_TONE,
        soundGroup = MeditationSoundGroup.THIRD_EYE,
        baseHz = 852.0,
        beatHz = 0.0,
        whatIsEs = "Tono armónico agudo y tenue generado en 852 Hz dentro de la escala solfeggio contemporánea.",
        usedForEs = "Prácticas de atención en el entrecejo y claridad interior subjetiva, según la tradición.",
        evidenceEs = "Sin evidencia sólida en ensayos clínicos sobre efectos propios de esta frecuencia."
    ),
    TONE_936(
        labelEs = "Tono 936 Hz",
        shortChipEs = "936 Hz",
        category = ThirdEyeFrequencyCategory.PURE_TONE,
        soundGroup = MeditationSoundGroup.THIRD_EYE,
        baseHz = 936.0,
        beatHz = 0.0,
        whatIsEs = "Tono agudo suave de 936 Hz sintetizado sin conexión a bajo volumen.",
        usedForEs = "Focalización contemplativa en el entrecejo y calma mental silenciosa, según la tradición.",
        evidenceEs = "Sin evidencia sólida que demuestre efectos específicos distintos a cualquier sonido relajante."
    ),
    TONE_963(
        labelEs = "Tono 963 Hz",
        shortChipEs = "963 Hz",
        category = ThirdEyeFrequencyCategory.PURE_TONE,
        soundGroup = MeditationSoundGroup.THIRD_EYE,
        baseHz = 963.0,
        beatHz = 0.0,
        whatIsEs = "Tono agudo de 963 Hz, el más alto de las escalas meditativas solfeggio modernas.",
        usedForEs = "Meditación de quietud, apertura atencional y contemplación nocturna, según la tradición.",
        evidenceEs = "Sin evidencia sólida de actividad cerebral diferencial atribuible a los 963 Hz."
    ),
    CRYSTAL_BOWL(
        labelEs = "Cuenco de cristal",
        shortChipEs = "Cuenco de cristal",
        category = ThirdEyeFrequencyCategory.INSTRUMENT_SYNTH,
        soundGroup = MeditationSoundGroup.THIRD_EYE,
        baseHz = 288.0,
        beatHz = 0.0,
        whatIsEs = "Síntesis procedimental con armónicos cristalinos limpios y oscilación lenta inspirada en cuencos de cuarzo.",
        usedForEs = "Acompañar la atención tranquila en el entrecejo y la visualización índigo, según la tradición.",
        evidenceEs = "Favorece la relajación subjetiva como música ambiental, sin evidencia sólida de efectos terapéuticos específicos."
    ),

    // --- Meditación profunda ---
    TONE_111(
        labelEs = "Tono 111 Hz",
        shortChipEs = "111 Hz",
        category = ThirdEyeFrequencyCategory.PURE_TONE,
        soundGroup = MeditationSoundGroup.DEEP_MEDITATION,
        baseHz = 111.0,
        beatHz = 0.0,
        whatIsEs = "Tono grave estable generado a 111 Hz con fundido suave de entrada y salida.",
        usedForEs = "Relajación corporal profunda, quietud y meditación introspectiva en cámaras acústicas, según la tradición.",
        evidenceEs = "Existen hipótesis preliminares y estudios pequeños no concluyentes; sin evidencia sólida de efectos específicos."
    ),
    TONE_OM_136_1(
        labelEs = "136,1 Hz · Tono Om",
        shortChipEs = "136,1 Hz · Om",
        category = ThirdEyeFrequencyCategory.PURE_TONE,
        soundGroup = MeditationSoundGroup.DEEP_MEDITATION,
        baseHz = 136.1,
        beatHz = 0.0,
        whatIsEs = "Tono grave de 136,1 Hz (nota Do sostenido aproximada de tanpura e himnos clásicos asociados al Om).",
        usedForEs = "Anclar la respiración lenta y acompañar la meditación profunda, según la tradición.",
        evidenceEs = "Sin evidencia sólida de efectos biológicos específicos de los 136,1 Hz frente a otros tonos graves."
    ),
    TONE_MOON_210_42(
        labelEs = "210,42 Hz · Tono de la Luna",
        shortChipEs = "210,42 Hz · Luna",
        category = ThirdEyeFrequencyCategory.PURE_TONE,
        soundGroup = MeditationSoundGroup.DEEP_MEDITATION,
        baseHz = 210.42,
        beatHz = 0.0,
        whatIsEs = "Tono medio-grave de 210,42 Hz asociado en sistemas de octava cósmica al mes sinódico lunar.",
        usedForEs = "Preparación serena para el descanso nocturno y equilibrio emocional tranquilo, según la tradición.",
        evidenceEs = "Sin evidencia sólida de influencia directa sobre la calidad del sueño o la actividad onírica."
    ),
    TONE_432(
        labelEs = "Tono 432 Hz",
        shortChipEs = "432 Hz",
        category = ThirdEyeFrequencyCategory.PURE_TONE,
        soundGroup = MeditationSoundGroup.DEEP_MEDITATION,
        baseHz = 432.0,
        beatHz = 0.0,
        whatIsEs = "Tono puro de 432 Hz empleado como referencia de afinación alternativa.",
        usedForEs = "Fomentar sensación de armonía tranquila al meditar o respirar lento, según la tradición.",
        evidenceEs = "Sin evidencia sólida de ventajas médicas o acústicas reales respecto a la afinación estándar de 440 Hz."
    ),
    TONE_528(
        labelEs = "Tono 528 Hz",
        shortChipEs = "528 Hz",
        category = ThirdEyeFrequencyCategory.PURE_TONE,
        soundGroup = MeditationSoundGroup.DEEP_MEDITATION,
        baseHz = 528.0,
        beatHz = 0.0,
        whatIsEs = "Tono continuo de 528 Hz perteneciente a la escala solfeggio contemporánea.",
        usedForEs = "Sesiones de calma, equilibrio simbólico y reducción subjetiva de tensión, según la tradición.",
        evidenceEs = "Sin evidencia sólida que confirme efectos biológicos específicos en seres humanos."
    ),
    BINAURAL_DELTA_2(
        labelEs = "Binaural Delta 2 Hz",
        shortChipEs = "Delta 2 Hz",
        category = ThirdEyeFrequencyCategory.BINAURAL,
        soundGroup = MeditationSoundGroup.DEEP_MEDITATION,
        baseHz = 200.0,
        beatHz = 2.0,
        whatIsEs = "Pulso binaural estéreo con 200 Hz en oído izquierdo y 202 Hz en derecho (diferencia de 2 Hz). Requiere audífonos.",
        usedForEs = "Quietud profunda previa al sueño nocturno, según la tradición meditativa moderna.",
        evidenceEs = "Sin evidencia sólida; la investigación sobre arrastre de ondas delta con binaurales es limitada e inconsistente."
    ),
    BINAURAL_THETA_6(
        labelEs = "Binaural Theta 6 Hz",
        shortChipEs = "Theta 6 Hz",
        category = ThirdEyeFrequencyCategory.BINAURAL,
        soundGroup = MeditationSoundGroup.DEEP_MEDITATION,
        baseHz = 200.0,
        beatHz = 6.0,
        whatIsEs = "Pulso binaural estéreo con 200 Hz izquierdo y 206 Hz derecho (batimiento de 6 Hz). Requiere audífonos.",
        usedForEs = "Meditación profunda, relajación mental e imaginería tranquila, según la tradición.",
        evidenceEs = "Sin evidencia sólida; los estudios reportan resultados modestos e variables más allá del descanso subjetivo."
    ),
    BINAURAL_SCHUMANN_7_83(
        labelEs = "Binaural 7,83 Hz · Schumann",
        shortChipEs = "Schumann 7,83 Hz",
        category = ThirdEyeFrequencyCategory.BINAURAL,
        soundGroup = MeditationSoundGroup.DEEP_MEDITATION,
        baseHz = 200.0,
        beatHz = 7.83,
        whatIsEs = "Binaural estéreo sobre portadora de 200 Hz izq / 207,83 Hz der (diferencia 7,83 Hz, valor nominal de la resonancia Schumann). Requiere audífonos.",
        usedForEs = "Meditación contemplativa y sensación simbólica de enraizamiento calmo, según la tradición.",
        evidenceEs = "Sin evidencia sólida de que la frecuencia 7,83 Hz sincronice ritmos cerebrales o produzca efectos terapéuticos."
    ),
    BINAURAL_ALPHA_10(
        labelEs = "Binaural Alfa 10 Hz",
        shortChipEs = "Alfa 10 Hz",
        category = ThirdEyeFrequencyCategory.BINAURAL,
        soundGroup = MeditationSoundGroup.DEEP_MEDITATION,
        baseHz = 200.0,
        beatHz = 10.0,
        whatIsEs = "Pulso binaural estéreo con 200 Hz izquierdo y 210 Hz derecho (diferencia de 10 Hz). Requiere audífonos.",
        usedForEs = "Descanso sereno en vigilia y atención relajada sin somnolencia excesiva, según la tradición.",
        evidenceEs = "Sin evidencia sólida; los ensayos controlados no muestran resultados consistentes de arrastre alfa."
    ),
    TIBETAN_BOWLS(
        labelEs = "Cuencos tibetanos",
        shortChipEs = "Cuencos tibetanos",
        category = ThirdEyeFrequencyCategory.INSTRUMENT_SYNTH,
        soundGroup = MeditationSoundGroup.DEEP_MEDITATION,
        baseHz = 144.0,
        beatHz = 0.0,
        whatIsEs = "Síntesis multicapa con parciales metálicos inarmónicos y pulsaciones lentas que emulan cuencos cantores.",
        usedForEs = "Acompañar escaneo corporal y profundizar la quietud meditativa, según la tradición.",
        evidenceEs = "Puede resultar relajante como paisaje sonoro contemplativo, sin evidencia sólida de mecanismos curativos propios."
    ),
    SOFT_GONG(
        labelEs = "Gong suave",
        shortChipEs = "Gong suave",
        category = ThirdEyeFrequencyCategory.INSTRUMENT_SYNTH,
        soundGroup = MeditationSoundGroup.DEEP_MEDITATION,
        baseHz = 84.0,
        beatHz = 0.0,
        whatIsEs = "Resonancia grave y progresiva de bronce sintetizada sin golpes bruscos, con armónicos profundos.",
        usedForEs = "Inmersión auditiva y descarga progresiva de tensión antes de dormir, según la tradición.",
        evidenceEs = "Sin evidencia sólida más allá del bienestar auditivo habitual de sonidos graves sostenidos."
    ),
    OM_DRONE(
        labelEs = "Zumbido Om",
        shortChipEs = "Zumbido Om",
        category = ThirdEyeFrequencyCategory.INSTRUMENT_SYNTH,
        soundGroup = MeditationSoundGroup.DEEP_MEDITATION,
        baseHz = 136.1,
        beatHz = 0.0,
        whatIsEs = "Bordón vocal armónico continuo con formantes suaves inspirado en la resonancia del canto Om.",
        usedForEs = "Mantener un foco continuo durante la respiración y aquietar el diálogo interno, según la tradición.",
        evidenceEs = "Sin evidencia sólida de efectos específicos del sonido Om; ayuda como estímulo constante de enfoque."
    ),
    HARMONIC_BOWL(
        labelEs = "Cuenco armónico",
        shortChipEs = "Cuenco armónico",
        category = ThirdEyeFrequencyCategory.INSTRUMENT_SYNTH,
        soundGroup = MeditationSoundGroup.DEEP_MEDITATION,
        baseHz = 108.0,
        beatHz = 0.0,
        whatIsEs = "Bordón armónico tenue generado a partir de 108 Hz y sus sobretonos suaves.",
        usedForEs = "Sostener un fondo continuo y discreto durante sesiones nocturnas de respiración, según la tradición.",
        evidenceEs = "Sin evidencia sólida de efectos propios; actúa como sonido de fondo uniforme y tranquilo."
    ),

    // --- Visualización ---
    SHAMANIC_DRUM_4HZ(
        labelEs = "Tambor lento (4 golpes/s)",
        shortChipEs = "Tambor 4 golpes/s",
        category = ThirdEyeFrequencyCategory.INSTRUMENT_SYNTH,
        soundGroup = MeditationSoundGroup.VISUALIZATION,
        baseHz = 68.0,
        beatHz = 4.0,
        whatIsEs = "Pulso constante y suave de tambor grave generado a 4 golpes por segundo (4 Hz) sin saltos.",
        usedForEs = "Ritmo de acompañamiento para visualización guiada e imaginería interior, según la tradición.",
        evidenceEs = "Sin evidencia sólida que demuestre cambios cerebrales garantizados, aunque un ritmo estable facilita concentrarse."
    ),
    WIND_CHIMES(
        labelEs = "Campanillas de viento",
        shortChipEs = "Campanillas de viento",
        category = ThirdEyeFrequencyCategory.INSTRUMENT_SYNTH,
        soundGroup = MeditationSoundGroup.VISUALIZATION,
        baseHz = 587.33,
        beatHz = 0.0,
        whatIsEs = "Notas pentatónicas cristalinas espaciadas sobre una brisa ligera generada procedimentalmente.",
        usedForEs = "Ambientar escenarios tranquilos en prácticas de visualización nocturna, según la tradición.",
        evidenceEs = "Sin evidencia sólida de efectos específicos; funciona como ambiente sonoro apacible para imaginar con calma."
    ),
    ETHEREAL_ATMOSPHERE(
        labelEs = "Atmósfera etérea",
        shortChipEs = "Atmósfera etérea",
        category = ThirdEyeFrequencyCategory.INSTRUMENT_SYNTH,
        soundGroup = MeditationSoundGroup.VISUALIZATION,
        baseHz = 146.83,
        beatHz = 0.0,
        whatIsEs = "Colchón armónico envolvente de evolución lenta con acordes abiertos y modulación suave.",
        usedForEs = "Sumergirse en visualizaciones guiadas y transición serena hacia el descanso, según la tradición.",
        evidenceEs = "Sin evidencia sólida de propiedades clínicas distintas a la música ambiental relajante."
    );

    val requiresHeadphones: Boolean
        get() = category == ThirdEyeFrequencyCategory.BINAURAL

    val traditionNoteEs: String
        get() = "$usedForEs $evidenceEs"
}

enum class ThirdEyeBackdropMix(
    val labelEs: String
) {
    NONE("Sin mezcla"),
    SOFT_RAIN("Con lluvia"),
    NIGHT_WAVES("Con olas")
}

enum class AmbientSoundscape(
    val labelEs: String,
    val descriptionEs: String
) {
    SILENCE(
        labelEs = "Solo campana",
        descriptionEs = "Campana suave al inicio y al final."
    ),
    SOFT_RAIN(
        labelEs = "Lluvia suave",
        descriptionEs = "Llovizna tibia generada sin conexión."
    ),
    NIGHT_WAVES(
        labelEs = "Oleaje nocturno",
        descriptionEs = "Olas lentas y envolventes."
    ),
    LUNAR_HUM(
        labelEs = "Cuenco armónico",
        descriptionEs = "Resonancia grave continua muy tenue."
    )
}

data class BreathingPhase(
    val label: String,
    val durationSeconds: Int,
    val kind: BreathingPhaseKind
)

enum class BreathingPhaseKind {
    INHALE,
    HOLD_FULL,
    EXHALE,
    HOLD_EMPTY
}

data class BreathingStateSnapshot(
    val phase: BreathingPhase,
    val phaseIndex: Int,
    val totalPhases: Int,
    val secondsRemainingInPhase: Int,
    val phaseProgress: Float
)

data class GuidedMeditationStep(
    val title: String,
    val instruction: String
)

data class MeditationSessionRecord(
    val id: String = UUID.randomUUID().toString(),
    val mode: MeditationMode,
    val soundscape: AmbientSoundscape,
    val durationMinutes: Int,
    val completedSeconds: Int,
    val startedAtMillis: Long,
    val completedAtMillis: Long,
    val updatedAtMillis: Long = completedAtMillis,
    val deleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING
)

data class MeditationStats(
    val currentStreakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val totalSessions: Int = 0,
    val totalMinutes: Int = 0
)

object MeditationContent {

    const val FREE_DURATION_MINUTES = 0
    val AVAILABLE_DURATIONS_MINUTES = listOf(5, 10, 15, 20)

    private val phases46 = listOf(
        BreathingPhase("Inhala suave", 4, BreathingPhaseKind.INHALE),
        BreathingPhase("Exhala lento", 6, BreathingPhaseKind.EXHALE)
    )

    private val phasesBox = listOf(
        BreathingPhase("Inhala", 4, BreathingPhaseKind.INHALE),
        BreathingPhase("Mantén", 4, BreathingPhaseKind.HOLD_FULL),
        BreathingPhase("Exhala", 4, BreathingPhaseKind.EXHALE),
        BreathingPhase("Mantén", 4, BreathingPhaseKind.HOLD_EMPTY)
    )

    fun phasesFor(mode: MeditationMode): List<BreathingPhase> {
        return when (mode) {
            MeditationMode.BREATHING_4_6 -> phases46
            MeditationMode.BREATHING_BOX -> phasesBox
            else -> phases46
        }
    }

    fun breathingSnapshotAt(mode: MeditationMode, elapsedMillis: Long): BreathingStateSnapshot {
        val phases = phasesFor(mode)
        val totalCycleMs = phases.sumOf { it.durationSeconds * 1000L }.coerceAtLeast(1000L)
        val safeElapsed = elapsedMillis.coerceAtLeast(0L)
        var inCycleMs = safeElapsed % totalCycleMs

        phases.forEachIndexed { idx, phase ->
            val phaseMs = phase.durationSeconds * 1000L
            if (inCycleMs < phaseMs || idx == phases.lastIndex) {
                val progress = (inCycleMs.toFloat() / phaseMs.toFloat()).coerceIn(0f, 1f)
                val remainingMs = (phaseMs - inCycleMs).coerceAtLeast(0L)
                val secondsRemaining = ((remainingMs + 999L) / 1000L).toInt()
                    .coerceIn(1, phase.durationSeconds)
                return BreathingStateSnapshot(
                    phase = phase,
                    phaseIndex = idx,
                    totalPhases = phases.size,
                    secondsRemainingInPhase = secondsRemaining,
                    phaseProgress = progress
                )
            }
            inCycleMs -= phaseMs
        }

        val fallback = phases.first()
        return BreathingStateSnapshot(
            phase = fallback,
            phaseIndex = 0,
            totalPhases = phases.size,
            secondsRemainingInPhase = fallback.durationSeconds,
            phaseProgress = 0f
        )
    }

    val bodyScanSteps: List<GuidedMeditationStep> = listOf(
        GuidedMeditationStep(
            title = "1. Acomoda el cuerpo",
            instruction = "Recuéstate boca arriba o de lado, deja que el colchón sostenga todo tu peso y realiza tres exhalaciones largas."
        ),
        GuidedMeditationStep(
            title = "2. Frente, ojos y mandíbula",
            instruction = "Suaviza el entrecejo, deja que los párpados descansen sin apretar y separa ligeramente los dientes soltando la mandíbula."
        ),
        GuidedMeditationStep(
            title = "3. Cuello, hombros y brazos",
            instruction = "Deja caer los hombros lejos de las orejas. Siente cómo el peso se derrite por tus brazos, muñecas y dedos de las manos."
        ),
        GuidedMeditationStep(
            title = "4. Pecho y respiración",
            instruction = "Observa cómo sube y baja tu pecho sin forzar el aire. Cada exhalación libera un poco más de tensión del día."
        ),
        GuidedMeditationStep(
            title = "5. Abdomen y espalda",
            instruction = "Ablanda el abdomen y siente toda la espalda apoyada con calidez sobre la cama, vértebra a vértebra."
        ),
        GuidedMeditationStep(
            title = "6. Caderas, piernas y rodillas",
            instruction = "Suelta cualquier esfuerzo en las caderas, muslos, rodillas y pantorrillas. Permite que las piernas se sientan pesadas y tibias."
        ),
        GuidedMeditationStep(
            title = "7. Pies y descanso total",
            instruction = "Relaja tobillos y plantas de los pies. Todo tu cuerpo está en calma, listo para un sueño profundo y reparador."
        )
    )

    val sleepVisualizationSteps: List<GuidedMeditationStep> = listOf(
        GuidedMeditationStep(
            title = "1. El umbral de la noche",
            instruction = "Cierra los ojos e imagina que estás en una terraza tranquila mirando un cielo despejado lleno de estrellas serenas."
        ),
        GuidedMeditationStep(
            title = "2. Brisa tibia",
            instruction = "Siente una brisa suave y fresca sobre tu rostro que se lleva poco a poco las prisas y pendientes del día."
        ),
        GuidedMeditationStep(
            title = "3. Sendero iluminado",
            instruction = "Visualiza un sendero de piedra suave bajo una luna plateada que avanza hacia un bosque silencioso junto al agua."
        ),
        GuidedMeditationStep(
            title = "4. Orilla en calma",
            instruction = "Llegas frente a un lago quieto como un espejo. El agua refleja la luz lunar mientras escuchas su vaivén lento."
        ),
        GuidedMeditationStep(
            title = "5. Refugio interior",
            instruction = "Te recuestas sobre una manta mullida junto a la orilla. Aquí todo es seguro, silencioso y sin exigencias."
        ),
        GuidedMeditationStep(
            title = "6. Puente hacia los sueños",
            instruction = "Con cada exhalación te hundes un poco más en la quietud nocturna, abriendo espacio a sueños claros y tranquilos."
        )
    )

    val thirdEyeSteps: List<GuidedMeditationStep> = listOf(
        GuidedMeditationStep(
            title = "1. Postura cómoda",
            instruction = "Siéntate con la espalda erguida y relajada, o recuéstate cómodo. Suelta los hombros y destensa la mandíbula."
        ),
        GuidedMeditationStep(
            title = "2. Respiración pausada",
            instruction = "Inhala con suavidad por la nariz y exhala un poco más lento, dejando que el cuerpo pierda rigidez."
        ),
        GuidedMeditationStep(
            title = "3. Atención suave en el entrecejo",
            instruction = "Cierra los párpados con ligereza. Lleva tu atención al espacio entre las cejas sin forzar la vista ni apretar los ojos."
        ),
        GuidedMeditationStep(
            title = "4. Visualización índigo",
            instruction = "Imagina una luz o esfera suave de color azul índigo en calma, sin exigir nitidez ni esfuerzo."
        ),
        GuidedMeditationStep(
            title = "5. Reposo sin tensión",
            instruction = "Permanece observando con naturalidad el tono y el color índigo. Si notas cansancio visual, relaja la mirada hacia la oscuridad detrás de los párpados."
        )
    )

    fun stepsFor(mode: MeditationMode): List<GuidedMeditationStep> {
        return when (mode) {
            MeditationMode.BODY_SCAN -> bodyScanSteps
            MeditationMode.SLEEP_VISUALIZATION -> sleepVisualizationSteps
            MeditationMode.THIRD_EYE -> thirdEyeSteps
            else -> emptyList()
        }
    }

    fun stepIndexAt(
        mode: MeditationMode,
        elapsedMillis: Long,
        totalDurationMillis: Long
    ): Int {
        val steps = stepsFor(mode)
        if (steps.isEmpty()) return 0
        if (totalDurationMillis <= 0L) {
            return (elapsedMillis.coerceAtLeast(0L) / 90_000L).toInt().coerceIn(0, steps.lastIndex)
        }
        val fraction = (elapsedMillis.toFloat() / totalDurationMillis.toFloat()).coerceIn(0f, 0.9999f)
        return (fraction * steps.size).toInt().coerceIn(0, steps.lastIndex)
    }

    fun breathingVoiceCue(kind: BreathingPhaseKind): String {
        return when (kind) {
            BreathingPhaseKind.INHALE -> "Inhala"
            BreathingPhaseKind.HOLD_FULL, BreathingPhaseKind.HOLD_EMPTY -> "Mantén"
            BreathingPhaseKind.EXHALE -> "Exhala"
        }
    }

    fun guidedStepVoiceText(step: GuidedMeditationStep): String {
        val cleanTitle = step.title.replace(Regex("^\\d+\\.\\s*"), "").trim()
        val cleanInstruction = step.instruction.trim()
        return if (cleanTitle.isEmpty()) {
            cleanInstruction
        } else {
            "$cleanTitle. $cleanInstruction"
        }
    }
}

object MeditationStreakCalculator {

    fun calculate(
        sessions: List<MeditationSessionRecord>,
        nowMillis: Long = System.currentTimeMillis()
    ): MeditationStats {
        if (sessions.isEmpty()) return MeditationStats()

        val totalSessions = sessions.size
        val totalMinutes = sessions.sumOf { (it.completedSeconds / 60).coerceAtLeast(1) }

        val uniqueEpochDays = sessions
            .map { epochDayOf(it.completedAtMillis) }
            .distinct()
            .sorted()

        // Best streak across all history
        var bestStreak = 0
        var run = 0
        var previousDay: Long? = null
        for (day in uniqueEpochDays) {
            run = if (previousDay != null && day == previousDay + 1L) {
                run + 1
            } else {
                1
            }
            if (run > bestStreak) bestStreak = run
            previousDay = day
        }

        // Current streak (counts consecutive days up to today, or up to yesterday if today has no session yet)
        val daySet = uniqueEpochDays.toHashSet()
        val today = epochDayOf(nowMillis)
        val anchorDay = when {
            today in daySet -> today
            (today - 1L) in daySet -> today - 1L
            else -> null
        }

        var currentStreak = 0
        if (anchorDay != null) {
            var cursor = anchorDay
            while (cursor in daySet) {
                currentStreak++
                cursor--
            }
        }

        return MeditationStats(
            currentStreakDays = currentStreak,
            bestStreakDays = bestStreak,
            totalSessions = totalSessions,
            totalMinutes = totalMinutes
        )
    }

    private fun epochDayOf(millis: Long): Long {
        val key = dayKeyFromMillis(millis)
        val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(key.year, key.month, key.day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis / 86_400_000L
    }
}
