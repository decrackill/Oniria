package com.example.domain.model

import java.util.UUID

enum class DreamType(val labelEs: String, val shortDescEs: String) {
    NORMAL("Normal", "Sueño cotidiano"),
    LUCIDO("Lúcido", "Consciencia dentro del sueño"),
    PESADILLA("Pesadilla", "Sueño intenso o angustiante"),
    RECURRENTE("Recurrente", "Escena o tema repetido"),
    RARO("Raro", "Extraño o surrealista"),
    VIVIDO("Vívido", "Muy real y detallado"),
    VUELO("De vuelo", "Volar o flotar"),
    FALSO_DESPERTAR("Falso despertar", "Creer que ya despertaste"),
    PARALISIS("Parálisis del sueño", "Despertar sin poder moverse"),
    PROFETICO("Profético", "Simbólico o premonitorio"),
    NOSTALGICO("Nostálgico", "Recuerdos o tiempos pasados"),
    EROTICO("Erótico", "Íntimo o sensual"),
    INFANCIA("De infancia", "Escenas de la niñez"),
    DIFUNTOS("Con difuntos", "Personas fallecidas"),
    ANSIEDAD("De ansiedad", "Examen, retraso o desnudez"),
    FRAGMENTADO("Fragmentado", "Escenas sueltas o cortadas")
}

data class CustomDreamType(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val colorHex: String = DEFAULT_COLOR_HEX,
    val createdAt: Long = System.currentTimeMillis()
) {
    val typeKey: String get() = keyForName(name)

    companion object {
        const val KEY_PREFIX = "custom:"
        const val DEFAULT_COLOR_HEX = "#B39DDB"

        val PRESET_COLOR_HEXES: List<String> = listOf(
            "#7ED6DF", // Cyan
            "#C5B4FF", // Lavender
            "#F4C97A", // Gold
            "#FF7B89", // Coral
            "#7CE0B5", // Emerald
            "#E0A9FF", // Violet
            "#9FB4FF", // Indigo
            "#FFAB76", // Peach
            "#F48FB1", // Rose
            "#81D4FA"  // Sky
        )

        fun keyForName(name: String): String = "$KEY_PREFIX${name.trim().lowercase()}"

        fun isCustomKey(key: String): Boolean = key.startsWith(KEY_PREFIX)

        fun nameFromKey(key: String): String? =
            if (isCustomKey(key)) key.removePrefix(KEY_PREFIX).trim().takeIf { it.isNotEmpty() } else null
    }
}

enum class EmotionFamily(val labelEs: String) {
    POSITIVE("Positivas"),
    NEGATIVE("Negativas"),
    NEUTRAL("Neutras o mixtas")
}

enum class DreamEmotion(
    val labelEs: String,
    val family: EmotionFamily,
    val isLegacy: Boolean = false
) {
    // Positivas
    ALEGRIA("Alegría", EmotionFamily.POSITIVE),
    ASOMBRO("Asombro", EmotionFamily.POSITIVE),
    PAZ("Paz", EmotionFamily.POSITIVE),
    AMOR("Amor", EmotionFamily.POSITIVE),
    GRATITUD("Gratitud", EmotionFamily.POSITIVE),
    ESPERANZA("Esperanza", EmotionFamily.POSITIVE),
    EUFORIA("Euforia", EmotionFamily.POSITIVE),
    LIBERTAD("Libertad", EmotionFamily.POSITIVE),
    CURIOSIDAD("Curiosidad", EmotionFamily.POSITIVE),
    TERNURA("Ternura", EmotionFamily.POSITIVE),
    ORGULLO("Orgullo", EmotionFamily.POSITIVE),
    SERENIDAD("Serenidad", EmotionFamily.POSITIVE),
    NOSTALGIA_AGRADABLE("Nostalgia agradable", EmotionFamily.POSITIVE),

    // Negativas
    MIEDO("Miedo", EmotionFamily.NEGATIVE),
    ANSIEDAD("Ansiedad", EmotionFamily.NEGATIVE),
    TRISTEZA("Tristeza", EmotionFamily.NEGATIVE),
    ANGUSTIA("Angustia", EmotionFamily.NEGATIVE),
    ENOJO("Enojo", EmotionFamily.NEGATIVE),
    CULPA("Culpa", EmotionFamily.NEGATIVE),
    VERGUENZA("Vergüenza", EmotionFamily.NEGATIVE),
    SOLEDAD("Soledad", EmotionFamily.NEGATIVE),
    IMPOTENCIA("Impotencia", EmotionFamily.NEGATIVE),
    ASCO("Asco", EmotionFamily.NEGATIVE),
    CELOS("Celos", EmotionFamily.NEGATIVE),
    DESESPERACION("Desesperación", EmotionFamily.NEGATIVE),
    NOSTALGIA_TRISTE("Nostalgia triste", EmotionFamily.NEGATIVE),

    // Neutras o mixtas
    CONFUSION("Confusión", EmotionFamily.NEUTRAL),
    EXTRANEZA("Extrañeza", EmotionFamily.NEUTRAL),
    SORPRESA("Sorpresa", EmotionFamily.NEUTRAL),
    CALMA("Calma", EmotionFamily.NEUTRAL),
    INDIFERENCIA("Indiferencia", EmotionFamily.NEUTRAL),
    INTRIGA("Intriga", EmotionFamily.NEUTRAL),
    DEJA_VU("Déjà vu", EmotionFamily.NEUTRAL),

    // Compatibilidad con sueños guardados previamente
    NOSTALGIA("Nostalgia", EmotionFamily.NEUTRAL, isLegacy = true),
    MISTERIO("Misterio", EmotionFamily.NEUTRAL, isLegacy = true),
    ALIVIO("Alivio", EmotionFamily.POSITIVE, isLegacy = true);

    companion object {
        val selectableEntries: List<DreamEmotion>
            get() = entries.filter { !it.isLegacy }

        fun selectableByFamily(family: EmotionFamily): List<DreamEmotion> =
            entries.filter { !it.isLegacy && it.family == family }
    }
}

enum class SyncStatus(val labelEs: String) {
    PENDING("Pendiente"),
    SYNCED("Sincronizado"),
    ERROR("Error")
}

data class Dream(
    val id: String = UUID.randomUUID().toString(),
    val titulo: String,
    val relato: String,
    val fechaHora: Long = System.currentTimeMillis(),
    val tipo: DreamType = DreamType.NORMAL,
    val customType: String = "",
    val emociones: List<DreamEmotion> = emptyList(),
    val customEmotions: List<String> = emptyList(),
    val intensidad: Int = 3,
    val claridad: Int = 3,
    val etiquetas: List<String> = emptyList(),
    val personas: List<String> = emptyList(),
    val lugares: List<String> = emptyList(),
    val calidadSueno: Int = 3,
    val notas: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING
) {
    fun allEmotionLabels(): List<String> = customEmotions + emociones.map { it.labelEs }
    fun isCustomType(): Boolean = customType.isNotBlank()
    fun effectiveTypeLabel(): String = customType.trim().ifBlank { tipo.labelEs }
    fun effectiveTypeKey(): String =
        if (customType.isNotBlank()) CustomDreamType.keyForName(customType) else tipo.name
}

data class DreamDraft(
    val draftKey: String,
    val dreamId: String,
    val titulo: String = "",
    val relato: String = "",
    val fechaHora: Long = System.currentTimeMillis(),
    val tipo: DreamType = DreamType.NORMAL,
    val customType: String = "",
    val emociones: List<DreamEmotion> = emptyList(),
    val customEmotions: List<String> = emptyList(),
    val intensidad: Int = 3,
    val claridad: Int = 3,
    val etiquetas: List<String> = emptyList(),
    val personas: List<String> = emptyList(),
    val lugares: List<String> = emptyList(),
    val calidadSueno: Int = 3,
    val notas: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val KEY_NEW = "new"
        fun keyForEdit(dreamId: String): String = "edit_$dreamId"
    }
}

data class DreamSuggestions(
    val tags: List<String> = emptyList(),
    val people: List<String> = emptyList(),
    val places: List<String> = emptyList()
)

data class ImportResult(
    val insertedCount: Int,
    val updatedCount: Int,
    val skippedCount: Int
) {
    val totalProcessed: Int get() = insertedCount + updatedCount + skippedCount
}

sealed interface SyncResult {
    data class Success(val syncedCount: Int, val pulledCount: Int) : SyncResult
    data class NotConfigured(val message: String) : SyncResult
    data class Error(val message: String) : SyncResult
}
