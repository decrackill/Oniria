package com.example.domain.model

import java.text.Normalizer
import java.util.UUID

enum class SuggestionTargetCategory(val labelEs: String) {
    TAG("Etiqueta"),
    PERSON("Persona"),
    PLACE("Lugar"),
    EMOTION("Emoción"),
    CUSTOM_EMOTION("Emoción propia"),
    DREAM_TYPE("Tipo de sueño")
}

enum class SuggestionSource(val priorityRank: Int, val baseScore: Int, val labelEs: String) {
    USED_HISTORY(priorityRank = 1, baseScore = 40, labelEs = "Ya usado"),
    ALIAS(priorityRank = 2, baseScore = 30, labelEs = "Alias"),
    DICTIONARY(priorityRank = 3, baseScore = 20, labelEs = "Símbolo"),
    KINSHIP(priorityRank = 4, baseScore = 15, labelEs = "Relación"),
    CAPITALIZED_ENTITY(priorityRank = 5, baseScore = 10, labelEs = "Detectado")
}

data class DreamAlias(
    val id: String = UUID.randomUUID().toString(),
    val triggers: List<String>,
    val targetValue: String,
    val category: SuggestionTargetCategory = SuggestionTargetCategory.PERSON
) {
    fun triggersDisplay(): String = triggers.joinToString(", ")
}

data class SuggestionFeedback(
    val key: String,
    val displayLabel: String,
    val learnedCategory: SuggestionTargetCategory? = null,
    val acceptCount: Int = 0,
    val dismissCount: Int = 0
)

data class NarrativeSuggestion(
    val id: String,
    val label: String,
    val category: SuggestionTargetCategory,
    val source: SuggestionSource,
    val requiresConfirmation: Boolean = false,
    val emotion: DreamEmotion? = null,
    val dreamType: DreamType? = null,
    val score: Int = source.baseScore,
    val feedbackKey: String
)

data class NarrativeAnalysisResult(
    val chipSuggestions: List<NarrativeSuggestion> = emptyList(),
    val emotionSuggestions: List<NarrativeSuggestion> = emptyList(),
    val dreamTypeSuggestion: NarrativeSuggestion? = null
)

object DreamNarrativeSuggester {

    private val combiningMarksRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val whitespaceRegex = Regex("\\s+")
    private val properTokenRegex = Regex("""(?<!\S)[A-ZÁÉÍÓÚÜÑ][a-záéíóúüñA-ZÁÉÍÓÚÜÑ'-]{1,30}""")

    private val ignoredCapitalizedWords = setOf(
        // Días y meses
        "lunes", "martes", "miercoles", "jueves", "viernes", "sabado", "domingo",
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "setiembre", "octubre", "noviembre", "diciembre",
        // Pronombres, artículos, preposiciones, conectores frecuentes
        "yo", "tu", "el", "ella", "nosotros", "nosotras", "ustedes", "ellos", "ellas",
        "mi", "mis", "su", "sus", "nuestro", "nuestra",
        "la", "las", "lo", "los", "un", "una", "unos", "unas",
        "en", "de", "del", "al", "con", "sin", "por", "para", "sobre", "entre", "hacia", "desde",
        "pero", "porque", "aunque", "cuando", "donde", "como", "mientras", "entonces", "luego",
        "despues", "antes", "si", "no", "ni", "que", "quien", "cual", "esto", "esta", "este",
        "eso", "esa", "ese", "aqui", "alli", "alla", "hoy", "ayer", "manana", "noche",
        "sueno", "suenos", "todo", "toda", "todos", "todas", "algo", "alguien", "nadie",
        "muy", "mas", "menos", "tan", "ya", "aun", "tambien", "solo", "solamente", "dios"
    )

    private data class SymbolDictionaryEntry(
        val label: String,
        val variants: List<String>
    )

    private val spanishSymbolDictionary: List<SymbolDictionaryEntry> = listOf(
        SymbolDictionaryEntry(
            label = "caída",
            variants = listOf(
                "caida", "caidas", "caer", "caia", "caian", "cayendo", "caigo",
                "cai", "cayo", "cayeron", "precipicio", "abismo", "desplomaba",
                "desplome", "resbalaba", "resbale", "tropezaba", "tropece"
            )
        ),
        SymbolDictionaryEntry(
            label = "agua",
            variants = listOf(
                "agua", "aguas", "rio", "rios", "lago", "lagos", "laguna",
                "lluvia", "llovia", "lloviendo", "inundacion", "inundado", "inundada",
                "piscina", "alberca", "nadar", "nadaba", "nadando", "ahogaba",
                "ahogarme", "sumergido", "sumergida", "cascada", "charco"
            )
        ),
        SymbolDictionaryEntry(
            label = "mar",
            variants = listOf(
                "mar", "mares", "oceano", "oceanos", "ola", "olas", "oleaje",
                "playa", "costa", "marea", "acantilado"
            )
        ),
        SymbolDictionaryEntry(
            label = "vuelo",
            variants = listOf(
                "vuelo", "volar", "volaba", "volaban", "volando", "vuele",
                "flotar", "flotaba", "flotando", "levitar", "levitaba", "levitando",
                "planeaba", "planear", "alas"
            )
        ),
        SymbolDictionaryEntry(
            label = "persecución",
            variants = listOf(
                "persecucion", "perseguia", "perseguian", "persiguen", "persiguiendo",
                "perseguido", "perseguida", "me seguia", "me seguian", "nos seguian",
                "huir", "huia", "huiamos", "huyendo", "escapar", "escapaba", "escapando",
                "corria de", "me acechaba", "acechando"
            )
        ),
        SymbolDictionaryEntry(
            label = "casa",
            variants = listOf(
                "casa", "casas", "hogar", "habitacion", "cuarto", "pasillo",
                "pasillos", "sotano", "atico", "tejado", "departamento", "vivienda"
            )
        ),
        SymbolDictionaryEntry(
            label = "clóset",
            variants = listOf("closet", "closets", "armario", "armarios", "ropero", "guardarropa")
        ),
        SymbolDictionaryEntry(
            label = "muerte",
            variants = listOf(
                "muerte", "morir", "moria", "murio", "murieron", "muerto", "muerta",
                "muertos", "fallecio", "fallecer", "cadaver", "funeral", "velorio",
                "ataud", "tumba", "cementerio", "panteon"
            )
        ),
        SymbolDictionaryEntry(
            label = "dientes",
            variants = listOf(
                "diente", "dientes", "muela", "muelas", "dentadura", "encias",
                "caian los dientes", "se me cayo un diente"
            )
        ),
        SymbolDictionaryEntry(
            label = "escuela",
            variants = listOf(
                "escuela", "colegio", "universidad", "facultad", "salon", "aula",
                "clases", "recreo", "profesor", "profesora", "maestro", "maestra"
            )
        ),
        SymbolDictionaryEntry(
            label = "examen",
            variants = listOf(
                "examen", "examenes", "prueba escrita", "evaluacion",
                "reprobar", "reprobe", "suspender el examen", "no habia estudiado"
            )
        ),
        SymbolDictionaryEntry(
            label = "animal",
            variants = listOf(
                "animal", "animales", "perro", "perros", "gato", "gatos",
                "serpiente", "serpientes", "vibora", "lobo", "lobos",
                "arana", "aranas", "pajaro", "pajaros", "ave", "aves",
                "caballo", "caballos", "leon", "tigre", "oso", "ciervo", "buho"
            )
        ),
        SymbolDictionaryEntry(
            label = "fuego",
            variants = listOf(
                "fuego", "llama", "llamas", "incendio", "incendiaba", "incendiar",
                "quemaba", "quemar", "ardiendo", "ardia", "hoguera", "brasas", "cenizas"
            )
        ),
        SymbolDictionaryEntry(
            label = "oscuridad",
            variants = listOf(
                "oscuridad", "oscuro", "oscura", "tinieblas", "penumbra",
                "sin luz", "apagon", "sombra", "sombras", "a oscuras"
            )
        ),
        SymbolDictionaryEntry(
            label = "bebé",
            variants = listOf(
                "bebe", "bebes", "recien nacido", "recien nacida", "cuna", "panal"
            )
        ),
        SymbolDictionaryEntry(
            label = "desnudez",
            variants = listOf(
                "desnudez", "desnudo", "desnuda", "desnudos", "sin ropa",
                "en ropa interior", "sin camisa", "descalzo", "descalza"
            )
        ),
        SymbolDictionaryEntry(
            label = "tormenta",
            variants = listOf(
                "tormenta", "tormentas", "rayo", "rayos", "relampago", "relampagos",
                "trueno", "truenos", "huracan", "vendaval", "tempestad", "granizo"
            )
        ),
        SymbolDictionaryEntry(
            label = "espejo",
            variants = listOf("espejo", "espejos", "reflejo", "reflejaba")
        ),
        SymbolDictionaryEntry(
            label = "laberinto",
            variants = listOf("laberinto", "perdido", "perdida", "no encontraba la salida")
        ),
        SymbolDictionaryEntry(
            label = "vehículo",
            variants = listOf("coche", "auto", "carro", "autobus", "camion", "tren", "avion")
        ),
        SymbolDictionaryEntry(
            label = "parálisis",
            variants = listOf(
                "paralisis", "inmovil", "no podia moverme", "no me podia mover",
                "sin voz", "no podia hablar", "no podia gritar"
            )
        )
    )

    private data class KinshipRule(
        val phrases: List<String>,
        val roleLabel: String
    )

    private val kinshipRules: List<KinshipRule> = listOf(
        KinshipRule(listOf("mi hermana", "mi hermanita"), "Hermana"),
        KinshipRule(listOf("mi hermano", "mi hermanito"), "Hermano"),
        KinshipRule(listOf("mi mama", "mi madre", "mi mami"), "Mamá"),
        KinshipRule(listOf("mi papa", "mi padre", "mi papi"), "Papá"),
        KinshipRule(listOf("mi abuela", "mi abuelita"), "Abuela"),
        KinshipRule(listOf("mi abuelo", "mi abuelito"), "Abuelo"),
        KinshipRule(listOf("mi tio"), "Tío"),
        KinshipRule(listOf("mi tia"), "Tía"),
        KinshipRule(listOf("mi prima"), "Prima"),
        KinshipRule(listOf("mi primo"), "Primo"),
        KinshipRule(listOf("mi sobrina"), "Sobrina"),
        KinshipRule(listOf("mi sobrino"), "Sobrino"),
        KinshipRule(listOf("mi cunada"), "Cuñada"),
        KinshipRule(listOf("mi cunado"), "Cuñado"),
        KinshipRule(listOf("mi suegra"), "Suegra"),
        KinshipRule(listOf("mi suegro"), "Suegro"),
        KinshipRule(listOf("mi ex", "mi exnovio", "mi exnovia", "mi expareja", "mi exesposo", "mi exesposa"), "Ex"),
        KinshipRule(listOf("mi jefe", "mi jefa"), "Jefe"),
        KinshipRule(listOf("mi pareja"), "Pareja"),
        KinshipRule(listOf("mi novio"), "Novio"),
        KinshipRule(listOf("mi novia"), "Novia"),
        KinshipRule(listOf("mi esposo", "mi marido"), "Esposo"),
        KinshipRule(listOf("mi esposa", "mi mujer"), "Esposa"),
        KinshipRule(listOf("mi hija"), "Hija"),
        KinshipRule(listOf("mi hijo"), "Hijo"),
        KinshipRule(listOf("mi mejor amigo", "mi amigo"), "Amigo"),
        KinshipRule(listOf("mi mejor amiga", "mi amiga"), "Amiga"),
        KinshipRule(listOf("mi vecino"), "Vecino"),
        KinshipRule(listOf("mi vecina"), "Vecina"),
        KinshipRule(listOf("mi companero"), "Compañero"),
        KinshipRule(listOf("mi companera"), "Compañera")
    )

    private val lucidityPhrases: List<String> = listOf(
        "supe que estaba sonando",
        "me di cuenta de que sonaba",
        "me di cuenta que sonaba",
        "me di cuenta de que estaba sonando",
        "me di cuenta que estaba sonando",
        "sabia que estaba sonando",
        "esto es un sueno",
        "estoy sonando",
        "tome conciencia en el sueno",
        "tome consciencia en el sueno",
        "me volvi lucido",
        "me volvi lucida",
        "sueno lucido",
        "controlaba el sueno",
        "pude controlar el sueno",
        "hice una prueba de realidad"
    )

    private val nightmarePhrases: List<String> = listOf(
        "pesadilla",
        "miedo",
        "terror",
        "aterrorizado",
        "aterrorizada",
        "aterrado",
        "aterrada",
        "espanto",
        "horror",
        "ansiedad",
        "panico",
        "angustia",
        "me atacaba",
        "me atacaban",
        "desperte asustado",
        "desperte asustada",
        "temia por mi vida"
    )

    private data class EmotionLexiconRule(
        val emotion: DreamEmotion,
        val phrases: List<String>
    )

    private val emotionRules: List<EmotionLexiconRule> = listOf(
        EmotionLexiconRule(
            DreamEmotion.ALEGRIA,
            listOf("me alegre", "alegre", "alegria", "feliz", "felicidad", "contento", "contenta", "reia a carcajadas", "muy feliz")
        ),
        EmotionLexiconRule(
            DreamEmotion.ASOMBRO,
            listOf("asombro", "asombrado", "asombrada", "maravillado", "maravillada", "boquiabierto", "impresionante")
        ),
        EmotionLexiconRule(
            DreamEmotion.PAZ,
            listOf("mucha paz", "en paz", "paz interior", "paz profunda", "plenitud")
        ),
        EmotionLexiconRule(
            DreamEmotion.AMOR,
            listOf("amor", "amaba", "enamorado", "enamorada", "mucho carino", "afecto")
        ),
        EmotionLexiconRule(
            DreamEmotion.GRATITUD,
            listOf("gratitud", "agradecido", "agradecida", "agradecimiento")
        ),
        EmotionLexiconRule(
            DreamEmotion.ESPERANZA,
            listOf("esperanza", "esperanzado", "esperanzada", "ilusionado", "ilusionada")
        ),
        EmotionLexiconRule(
            DreamEmotion.EUFORIA,
            listOf("euforia", "euforico", "euforica", "extasis", "emocion intensa")
        ),
        EmotionLexiconRule(
            DreamEmotion.LIBERTAD,
            listOf("libertad", "totalmente libre", "me senti libre", "me sentia libre")
        ),
        EmotionLexiconRule(
            DreamEmotion.CURIOSIDAD,
            listOf("curiosidad", "curioso", "curiosa", "me daba curiosidad", "queria investigar")
        ),
        EmotionLexiconRule(
            DreamEmotion.TERNURA,
            listOf("ternura", "tierno", "tierna", "conmovido", "conmovida")
        ),
        EmotionLexiconRule(
            DreamEmotion.ORGULLO,
            listOf("orgullo", "orgulloso", "orgullosa")
        ),
        EmotionLexiconRule(
            DreamEmotion.SERENIDAD,
            listOf("serenidad", "sereno", "serena", "apacible")
        ),
        EmotionLexiconRule(
            DreamEmotion.NOSTALGIA_AGRADABLE,
            listOf("nostalgia agradable", "nostalgia bonita", "dulce nostalgia", "grato recuerdo")
        ),
        EmotionLexiconRule(
            DreamEmotion.MIEDO,
            listOf("tenia miedo", "senti miedo", "miedo", "asustado", "asustada", "temor", "aterrado", "aterrada", "panico")
        ),
        EmotionLexiconRule(
            DreamEmotion.ANSIEDAD,
            listOf("ansiedad", "ansioso", "ansiosa", "nervioso", "nerviosa", "inquieto", "inquieta", "estres")
        ),
        EmotionLexiconRule(
            DreamEmotion.TRISTEZA,
            listOf("me senti triste", "me sentia triste", "triste", "tristeza", "lloraba", "llore", "desconsolado", "pena")
        ),
        EmotionLexiconRule(
            DreamEmotion.ANGUSTIA,
            listOf("angustiado", "angustiada", "angustia", "opresion en el pecho", "desasosiego")
        ),
        EmotionLexiconRule(
            DreamEmotion.ENOJO,
            listOf("enojo", "enojado", "enojada", "rabia", "furia", "furioso", "furiosa", "enfadado", "enfadada", "coraje")
        ),
        EmotionLexiconRule(
            DreamEmotion.CULPA,
            listOf("culpa", "culpable", "remordimiento", "remordimientos")
        ),
        EmotionLexiconRule(
            DreamEmotion.VERGUENZA,
            listOf("verguenza", "avergonzado", "avergonzada", "humillado", "humillada")
        ),
        EmotionLexiconRule(
            DreamEmotion.SOLEDAD,
            listOf("soledad", "me senti solo", "me sentia solo", "me senti sola", "me sentia sola", "abandonado", "abandonada")
        ),
        EmotionLexiconRule(
            DreamEmotion.IMPOTENCIA,
            listOf("impotencia", "impotente", "no podia hacer nada", "indefenso", "indefensa", "frustrado", "frustrada")
        ),
        EmotionLexiconRule(
            DreamEmotion.ASCO,
            listOf("asco", "asqueado", "asqueada", "repugnancia", "repulsivo", "nauseas")
        ),
        EmotionLexiconRule(
            DreamEmotion.CELOS,
            listOf("celos", "celoso", "celosa", "envidia")
        ),
        EmotionLexiconRule(
            DreamEmotion.DESESPERACION,
            listOf("desesperacion", "desesperado", "desesperada", "sin salida")
        ),
        EmotionLexiconRule(
            DreamEmotion.NOSTALGIA_TRISTE,
            listOf("nostalgia triste", "nostalgia", "melancolia", "melancolico", "extranaba mucho")
        ),
        EmotionLexiconRule(
            DreamEmotion.CONFUSION,
            listOf("confusion", "confundido", "confundida", "desconcertado", "desconcertada", "no entendia nada")
        ),
        EmotionLexiconRule(
            DreamEmotion.EXTRANEZA,
            listOf("extraneza", "extrano", "extrana", "muy raro", "surrealista", "bizarro")
        ),
        EmotionLexiconRule(
            DreamEmotion.SORPRESA,
            listOf("sorpresa", "sorprendido", "sorprendida", "me sorprendio", "inesperado")
        ),
        EmotionLexiconRule(
            DreamEmotion.CALMA,
            listOf("calma", "calmado", "calmada", "tranquilo", "tranquila")
        ),
        EmotionLexiconRule(
            DreamEmotion.INDIFERENCIA,
            listOf("indiferencia", "indiferente", "sin emocion", "no me importaba")
        ),
        EmotionLexiconRule(
            DreamEmotion.INTRIGA,
            listOf("intriga", "intrigado", "intrigada", "misterio", "misterioso")
        ),
        EmotionLexiconRule(
            DreamEmotion.DEJA_VU,
            listOf("deja vu", "ya habia vivido esto", "ya habia estado aqui", "sensacion de haberlo vivido")
        )
    )

    fun normalizeForMatch(text: String): String {
        if (text.isBlank()) return ""
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        val noAccents = combiningMarksRegex.replace(decomposed, "")
        return whitespaceRegex.replace(noAccents.lowercase(), " ").trim()
    }

    fun containsPhrase(normalizedHaystack: String, normalizedNeedle: String): Boolean {
        if (normalizedHaystack.isBlank() || normalizedNeedle.isBlank()) return false
        var searchFrom = 0
        while (true) {
            val idx = normalizedHaystack.indexOf(normalizedNeedle, startIndex = searchFrom)
            if (idx < 0) return false
            val beforeOk = idx == 0 || !isWordChar(normalizedHaystack[idx - 1])
            val endIdx = idx + normalizedNeedle.length
            val afterOk = endIdx == normalizedHaystack.length || !isWordChar(normalizedHaystack[endIdx])
            if (beforeOk && afterOk) return true
            searchFrom = idx + 1
        }
    }

    private fun isWordChar(c: Char): Boolean = c.isLetterOrDigit() || c == '_'

    fun feedbackKey(category: SuggestionTargetCategory, label: String): String =
        "${category.name}:${normalizeForMatch(label)}"

    fun entityFeedbackKey(label: String): String =
        "ENTITY:${normalizeForMatch(label)}"

    fun analyze(
        relato: String,
        usedSuggestions: DreamSuggestions,
        savedCustomEmotions: List<String>,
        aliases: List<DreamAlias>,
        feedbackMap: Map<String, SuggestionFeedback>,
        currentTags: List<String>,
        currentPeople: List<String>,
        currentPlaces: List<String>,
        currentEmotions: List<DreamEmotion>,
        currentCustomEmotions: List<String>,
        currentDreamType: DreamType,
        dismissedIds: Set<String>
    ): NarrativeAnalysisResult {
        if (relato.isBlank()) return NarrativeAnalysisResult()

        val normalizedRelato = normalizeForMatch(relato)

        val existingTagsNorm = currentTags.map { normalizeForMatch(it) }.toSet()
        val existingPeopleNorm = currentPeople.map { normalizeForMatch(it) }.toSet()
        val existingPlacesNorm = currentPlaces.map { normalizeForMatch(it) }.toSet()
        val existingCustomEmotionsNorm = currentCustomEmotions.map { normalizeForMatch(it) }.toSet()
        val existingEmotionsSet = currentEmotions.toSet()

        val candidates = ArrayList<NarrativeSuggestion>()
        val seenKeys = HashSet<String>()

        fun isAlreadyInDream(category: SuggestionTargetCategory, label: String, emotion: DreamEmotion?): Boolean {
            val norm = normalizeForMatch(label)
            return when (category) {
                SuggestionTargetCategory.TAG -> norm in existingTagsNorm
                SuggestionTargetCategory.PERSON -> norm in existingPeopleNorm
                SuggestionTargetCategory.PLACE -> norm in existingPlacesNorm
                SuggestionTargetCategory.CUSTOM_EMOTION -> norm in existingCustomEmotionsNorm
                SuggestionTargetCategory.EMOTION -> emotion != null && emotion in existingEmotionsSet
                SuggestionTargetCategory.DREAM_TYPE -> false
            }
        }

        fun lookupFeedback(category: SuggestionTargetCategory, label: String): SuggestionFeedback? {
            return feedbackMap[feedbackKey(category, label)]
                ?: feedbackMap[entityFeedbackKey(label)]
        }

        fun isSuppressed(feedback: SuggestionFeedback?): Boolean {
            if (feedback == null) return false
            return feedback.dismissCount >= 3 && feedback.dismissCount > feedback.acceptCount
        }

        fun addChipCandidate(
            rawLabel: String,
            defaultCategory: SuggestionTargetCategory,
            source: SuggestionSource,
            defaultRequiresConfirmation: Boolean = false
        ) {
            val cleanLabel = rawLabel.trim()
            if (cleanLabel.isEmpty()) return

            val entityFeedback = feedbackMap[entityFeedbackKey(cleanLabel)]
            val directFeedback = lookupFeedback(defaultCategory, cleanLabel)

            // If previously learned >= 3 times for an unconfirmed entity, use learnedCategory and 1-tap
            val resolvedFeedback = directFeedback ?: entityFeedback
            val effectiveCategory = if (defaultRequiresConfirmation &&
                resolvedFeedback != null &&
                resolvedFeedback.acceptCount >= 3 &&
                resolvedFeedback.learnedCategory != null &&
                resolvedFeedback.learnedCategory != SuggestionTargetCategory.EMOTION &&
                resolvedFeedback.learnedCategory != SuggestionTargetCategory.DREAM_TYPE
            ) {
                resolvedFeedback.learnedCategory
            } else {
                defaultCategory
            }

            val finalFeedback = lookupFeedback(effectiveCategory, cleanLabel) ?: resolvedFeedback
            val effectiveRequiresConfirmation = if (
                defaultRequiresConfirmation &&
                finalFeedback != null &&
                finalFeedback.acceptCount >= 3
            ) {
                false
            } else {
                defaultRequiresConfirmation
            }

            if (isAlreadyInDream(effectiveCategory, cleanLabel, null)) return
            if (isSuppressed(finalFeedback)) return

            val fbKey = if (effectiveRequiresConfirmation) {
                entityFeedbackKey(cleanLabel)
            } else {
                feedbackKey(effectiveCategory, cleanLabel)
            }
            val itemId = "chip:${effectiveCategory.name}:${normalizeForMatch(cleanLabel)}"
            val entityAltId = "chip:ENTITY:${normalizeForMatch(cleanLabel)}"
            if (itemId in dismissedIds || entityAltId in dismissedIds) return

            val dedupeKey = "${effectiveCategory.name}:${normalizeForMatch(cleanLabel)}"
            val labelOnlyKey = normalizeForMatch(cleanLabel)
            // Keep first (highest-priority source) when exact category+label matches; also avoid duplicating a proper noun already added as Person/Place/Tag
            if (!seenKeys.add(dedupeKey)) return
            if (source == SuggestionSource.CAPITALIZED_ENTITY && !seenKeys.add("any:$labelOnlyKey")) return
            seenKeys.add("any:$labelOnlyKey")

            val acceptBoost = (finalFeedback?.acceptCount ?: 0) * 15
            val dismissPenalty = (finalFeedback?.dismissCount ?: 0) * 5
            candidates.add(
                NarrativeSuggestion(
                    id = if (effectiveRequiresConfirmation) entityAltId else itemId,
                    label = cleanLabel,
                    category = effectiveCategory,
                    source = source,
                    requiresConfirmation = effectiveRequiresConfirmation,
                    score = source.baseScore + acceptBoost - dismissPenalty,
                    feedbackKey = fbKey
                )
            )
        }

        // Source 1: Previously used people, places, tags (in case/accent-insensitive match)
        usedSuggestions.people.forEach { person ->
            val norm = normalizeForMatch(person)
            if (containsPhrase(normalizedRelato, norm)) {
                addChipCandidate(person, SuggestionTargetCategory.PERSON, SuggestionSource.USED_HISTORY)
            }
        }
        usedSuggestions.places.forEach { place ->
            val norm = normalizeForMatch(place)
            if (containsPhrase(normalizedRelato, norm)) {
                addChipCandidate(place, SuggestionTargetCategory.PLACE, SuggestionSource.USED_HISTORY)
            }
        }
        usedSuggestions.tags.forEach { tag ->
            val norm = normalizeForMatch(tag)
            if (containsPhrase(normalizedRelato, norm)) {
                addChipCandidate(tag, SuggestionTargetCategory.TAG, SuggestionSource.USED_HISTORY)
            }
        }

        // Source 2: User-defined aliases
        aliases.forEach { alias ->
            val target = alias.targetValue.trim()
            if (target.isEmpty()) return@forEach
            val matched = alias.triggers.any { trigger ->
                val normTrigger = normalizeForMatch(trigger)
                normTrigger.isNotEmpty() && containsPhrase(normalizedRelato, normTrigger)
            }
            if (matched) {
                addChipCandidate(target, alias.category, SuggestionSource.ALIAS)
            }
        }

        // Source 3: Local Spanish symbol dictionary with conjugations & variants
        spanishSymbolDictionary.forEach { entry ->
            val matched = entry.variants.any { variant ->
                containsPhrase(normalizedRelato, variant)
            }
            if (matched) {
                addChipCandidate(entry.label, SuggestionTargetCategory.TAG, SuggestionSource.DICTIONARY)
            }
        }

        // Kinship & relationship detection ("mi hermana", "mi tío", "mi ex", "mi jefe", ...)
        kinshipRules.forEach { rule ->
            val matched = rule.phrases.any { phrase ->
                containsPhrase(normalizedRelato, phrase)
            }
            if (matched) {
                addChipCandidate(rule.roleLabel, SuggestionTargetCategory.PERSON, SuggestionSource.KINSHIP)
            }
        }

        // Source 4: Mid-sentence capitalized words -> Person or Place (requires confirmation unless learned >= 3x)
        extractMidSentenceCapitalizedWords(relato).forEach { token ->
            val norm = normalizeForMatch(token)
            if ("any:$norm" in seenKeys) return@forEach
            addChipCandidate(
                rawLabel = token,
                defaultCategory = SuggestionTargetCategory.PERSON,
                source = SuggestionSource.CAPITALIZED_ENTITY,
                defaultRequiresConfirmation = true
            )
        }

        val sortedChips = candidates.sortedWith(
            compareByDescending<NarrativeSuggestion> { it.score }
                .thenBy { it.source.priorityRank }
                .thenBy { it.label.lowercase() }
        )

        // Emotions detection (built-in rules + saved custom emotions)
        val emotionSuggestions = ArrayList<NarrativeSuggestion>()
        val seenEmotionKeys = HashSet<String>()

        savedCustomEmotions.forEach { custom ->
            val clean = custom.trim()
            val norm = normalizeForMatch(clean)
            if (clean.isEmpty() || !containsPhrase(normalizedRelato, norm)) return@forEach
            if (norm in existingCustomEmotionsNorm) return@forEach
            val fbKey = feedbackKey(SuggestionTargetCategory.CUSTOM_EMOTION, clean)
            val feedback = feedbackMap[fbKey]
            if (isSuppressed(feedback)) return@forEach
            val id = "emotion:custom:$norm"
            if (id in dismissedIds || !seenEmotionKeys.add("custom:$norm")) return@forEach
            val score = SuggestionSource.USED_HISTORY.baseScore +
                (feedback?.acceptCount ?: 0) * 15 - (feedback?.dismissCount ?: 0) * 5
            emotionSuggestions.add(
                NarrativeSuggestion(
                    id = id,
                    label = clean,
                    category = SuggestionTargetCategory.CUSTOM_EMOTION,
                    source = SuggestionSource.USED_HISTORY,
                    score = score,
                    feedbackKey = fbKey
                )
            )
        }

        emotionRules.forEach { rule ->
            if (rule.emotion in existingEmotionsSet) return@forEach
            val matched = rule.phrases.any { phrase -> containsPhrase(normalizedRelato, phrase) }
            if (!matched) return@forEach
            val fbKey = feedbackKey(SuggestionTargetCategory.EMOTION, rule.emotion.name)
            val feedback = feedbackMap[fbKey]
            if (isSuppressed(feedback)) return@forEach
            val id = "emotion:${rule.emotion.name}"
            if (id in dismissedIds || !seenEmotionKeys.add(rule.emotion.name)) return@forEach
            val score = SuggestionSource.DICTIONARY.baseScore +
                (feedback?.acceptCount ?: 0) * 15 - (feedback?.dismissCount ?: 0) * 5
            emotionSuggestions.add(
                NarrativeSuggestion(
                    id = id,
                    label = rule.emotion.labelEs,
                    category = SuggestionTargetCategory.EMOTION,
                    source = SuggestionSource.DICTIONARY,
                    emotion = rule.emotion,
                    score = score,
                    feedbackKey = fbKey
                )
            )
        }

        val sortedEmotions = emotionSuggestions.sortedByDescending { it.score }

        // Dream type suggestion: Lucidity takes precedence over Nightmare if both trigger
        val dreamTypeSuggestion = detectDreamTypeSuggestion(
            normalizedRelato = normalizedRelato,
            currentDreamType = currentDreamType,
            feedbackMap = feedbackMap,
            dismissedIds = dismissedIds,
            isSuppressed = ::isSuppressed
        )

        return NarrativeAnalysisResult(
            chipSuggestions = sortedChips,
            emotionSuggestions = sortedEmotions,
            dreamTypeSuggestion = dreamTypeSuggestion
        )
    }

    private fun detectDreamTypeSuggestion(
        normalizedRelato: String,
        currentDreamType: DreamType,
        feedbackMap: Map<String, SuggestionFeedback>,
        dismissedIds: Set<String>,
        isSuppressed: (SuggestionFeedback?) -> Boolean
    ): NarrativeSuggestion? {
        val lucidMatched = lucidityPhrases.any { containsPhrase(normalizedRelato, it) }
        if (lucidMatched && currentDreamType != DreamType.LUCIDO) {
            val id = "type:${DreamType.LUCIDO.name}"
            val fbKey = feedbackKey(SuggestionTargetCategory.DREAM_TYPE, DreamType.LUCIDO.name)
            if (id !in dismissedIds && !isSuppressed(feedbackMap[fbKey])) {
                return NarrativeSuggestion(
                    id = id,
                    label = DreamType.LUCIDO.labelEs,
                    category = SuggestionTargetCategory.DREAM_TYPE,
                    source = SuggestionSource.DICTIONARY,
                    dreamType = DreamType.LUCIDO,
                    feedbackKey = fbKey
                )
            }
        }

        val nightmareMatched = nightmarePhrases.any { containsPhrase(normalizedRelato, it) }
        if (nightmareMatched && currentDreamType != DreamType.PESADILLA) {
            val id = "type:${DreamType.PESADILLA.name}"
            val fbKey = feedbackKey(SuggestionTargetCategory.DREAM_TYPE, DreamType.PESADILLA.name)
            if (id !in dismissedIds && !isSuppressed(feedbackMap[fbKey])) {
                return NarrativeSuggestion(
                    id = id,
                    label = DreamType.PESADILLA.labelEs,
                    category = SuggestionTargetCategory.DREAM_TYPE,
                    source = SuggestionSource.DICTIONARY,
                    dreamType = DreamType.PESADILLA,
                    feedbackKey = fbKey
                )
            }
        }

        return null
    }

    fun extractMidSentenceCapitalizedWords(relato: String): List<String> {
        if (relato.isBlank()) return emptyList()
        val results = ArrayList<String>()
        val seen = HashSet<String>()

        properTokenRegex.findAll(relato).forEach { match ->
            val raw = match.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '"', '»', '”', '…')
            if (raw.length < 2) return@forEach

            // Ignore all-caps acronyms (e.g. ONU, VIP)
            if (raw.all { !it.isLetter() || it.isUpperCase() }) return@forEach

            // Walk backward past whitespace and opening quotes/parens to see if this begins a sentence
            var prevIdx = match.range.first - 1
            while (prevIdx >= 0 && (relato[prevIdx].isWhitespace() || relato[prevIdx] in "\"«“'(¿¡")) {
                prevIdx--
            }
            val isSentenceStart = prevIdx < 0 || relato[prevIdx] in ".!?\n…"
            if (isSentenceStart) return@forEach

            val norm = normalizeForMatch(raw)
            if (norm.isEmpty() || norm in ignoredCapitalizedWords) return@forEach

            if (seen.add(norm)) {
                results.add(raw)
            }
        }
        return results
    }
}
