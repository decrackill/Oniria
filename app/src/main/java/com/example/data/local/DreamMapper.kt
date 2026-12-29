package com.example.data.local

import com.example.domain.model.CustomDreamType
import com.example.domain.model.Dream
import com.example.domain.model.DreamDraft
import com.example.domain.model.DreamEmotion
import com.example.domain.model.DreamType
import com.example.domain.model.SyncStatus
import org.json.JSONArray
import org.json.JSONObject

fun DreamEntity.toDomain(): Dream = Dream(
    id = id,
    titulo = titulo,
    relato = relato,
    fechaHora = fechaHora,
    tipo = tipo,
    customType = customType,
    emociones = emociones,
    customEmotions = customEmotions,
    intensidad = intensidad,
    claridad = claridad,
    etiquetas = etiquetas,
    personas = personas,
    lugares = lugares,
    calidadSueno = calidadSueno,
    notas = notas,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deleted = deleted,
    syncStatus = syncStatus
)

fun Dream.toEntity(): DreamEntity = DreamEntity(
    id = id,
    titulo = titulo,
    relato = relato,
    fechaHora = fechaHora,
    tipo = tipo,
    customType = customType.trim(),
    emociones = emociones,
    customEmotions = customEmotions,
    intensidad = intensidad.coerceIn(1, 5),
    claridad = claridad.coerceIn(1, 5),
    etiquetas = etiquetas,
    personas = personas,
    lugares = lugares,
    calidadSueno = calidadSueno.coerceIn(1, 5),
    notas = notas,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deleted = deleted,
    syncStatus = syncStatus
)

fun DreamDraftEntity.toDomain(): DreamDraft = DreamDraft(
    draftKey = draftKey,
    dreamId = dreamId,
    titulo = titulo,
    relato = relato,
    fechaHora = fechaHora,
    tipo = tipo,
    customType = customType,
    emociones = emociones,
    customEmotions = customEmotions,
    intensidad = intensidad,
    claridad = claridad,
    etiquetas = etiquetas,
    personas = personas,
    lugares = lugares,
    calidadSueno = calidadSueno,
    notas = notas,
    updatedAt = updatedAt
)

fun DreamDraft.toEntity(): DreamDraftEntity = DreamDraftEntity(
    draftKey = draftKey,
    dreamId = dreamId,
    titulo = titulo,
    relato = relato,
    fechaHora = fechaHora,
    tipo = tipo,
    customType = customType.trim(),
    emociones = emociones,
    customEmotions = customEmotions,
    intensidad = intensidad.coerceIn(1, 5),
    claridad = claridad.coerceIn(1, 5),
    etiquetas = etiquetas,
    personas = personas,
    lugares = lugares,
    calidadSueno = calidadSueno.coerceIn(1, 5),
    notas = notas,
    updatedAt = updatedAt
)

object DreamJsonSerializer {
    fun customDreamTypeToJsonObject(type: CustomDreamType): JSONObject = JSONObject().apply {
        put("id", type.id)
        put("name", type.name)
        put("colorHex", type.colorHex)
        put("createdAt", type.createdAt)
    }

    fun dreamToJsonObject(dream: Dream): JSONObject = JSONObject().apply {
        put("id", dream.id)
        put("titulo", dream.titulo)
        put("relato", dream.relato)
        put("fechaHora", dream.fechaHora)
        put("tipo", dream.tipo.name)
        if (dream.customType.isNotBlank()) {
            put("customType", dream.customType.trim())
        }
        put("emociones", JSONArray(dream.emociones.map { it.name }))
        put("customEmotions", JSONArray(dream.customEmotions))
        put("intensidad", dream.intensidad)
        put("claridad", dream.claridad)
        put("etiquetas", JSONArray(dream.etiquetas))
        put("personas", JSONArray(dream.personas))
        put("lugares", JSONArray(dream.lugares))
        put("calidadSueno", dream.calidadSueno)
        put("notas", dream.notas)
        put("createdAt", dream.createdAt)
        put("updatedAt", dream.updatedAt)
        put("deleted", dream.deleted)
        put("syncStatus", dream.syncStatus.name)
    }

    fun toSyncPayloadJson(dreams: List<Dream>): String {
        val root = JSONObject()
        val array = JSONArray()
        dreams.forEach { array.put(dreamToJsonObject(it)) }
        root.put("dreams", array)
        return root.toString()
    }

    fun exportToJson(
        dreams: List<Dream>,
        customTypes: List<CustomDreamType> = emptyList()
    ): String {
        val root = JSONObject()
        root.put("app", "Oniria")
        root.put("version", 2)
        root.put("exportedAt", System.currentTimeMillis())

        val array = JSONArray()
        dreams.forEach { array.put(dreamToJsonObject(it)) }
        root.put("dreams", array)

        if (customTypes.isNotEmpty()) {
            val typesArray = JSONArray()
            customTypes.forEach { typesArray.put(customDreamTypeToJsonObject(it)) }
            root.put("customDreamTypes", typesArray)
        }
        return root.toString(2)
    }

    fun exportCustomDreamTypesToJson(customTypes: List<CustomDreamType>): String {
        val root = JSONObject()
        root.put("app", "Oniria")
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())
        val array = JSONArray()
        customTypes.forEach { array.put(customDreamTypeToJsonObject(it)) }
        root.put("customDreamTypes", array)
        return root.toString(2)
    }

    fun parseCustomDreamTypesFromJson(jsonString: String): List<CustomDreamType> {
        val trimmed = jsonString.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("[")) return emptyList()
        return runCatching {
            val root = JSONObject(trimmed)
            val array = root.optJSONArray("customDreamTypes") ?: return@runCatching emptyList()
            val now = System.currentTimeMillis()
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    if (name.isEmpty()) continue
                    val id = obj.optString("id").trim().ifBlank { java.util.UUID.randomUUID().toString() }
                    val colorHex = obj.optString("colorHex").trim().ifBlank { CustomDreamType.DEFAULT_COLOR_HEX }
                    add(
                        CustomDreamType(
                            id = id,
                            name = name,
                            colorHex = colorHex,
                            createdAt = obj.optLong("createdAt", now)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun importFromJson(jsonString: String): Result<List<Dream>> = runCatching {
        val trimmed = jsonString.trim()
        require(trimmed.isNotEmpty()) { "El archivo JSON está vacío." }

        val dreamsArray = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val root = JSONObject(trimmed)
            require(root.has("dreams")) { "El archivo JSON no contiene la clave 'dreams'." }
            root.getJSONArray("dreams")
        }

        val now = System.currentTimeMillis()
        buildList {
            for (i in 0 until dreamsArray.length()) {
                val obj = dreamsArray.getJSONObject(i)
                add(parseDreamObject(obj, index = i, defaultTime = now))
            }
        }
    }

    fun parseSyncResponseJson(jsonString: String): Result<List<Dream>> = runCatching {
        val trimmed = jsonString.trim()
        require(trimmed.isNotEmpty()) { "Respuesta vacía del servidor." }
        val root = JSONObject(trimmed)
        require(root.has("dreams")) { "La respuesta del servidor no contiene la clave 'dreams'." }
        val dreamsArray = root.getJSONArray("dreams")
        val now = System.currentTimeMillis()
        buildList {
            for (i in 0 until dreamsArray.length()) {
                val obj = dreamsArray.getJSONObject(i)
                add(parseDreamObject(obj, index = i, defaultTime = now))
            }
        }
    }

    private fun parseDreamObject(obj: JSONObject, index: Int, defaultTime: Long): Dream {
        val id = obj.optString("id").trim()
        require(id.isNotEmpty()) { "Registro en posición $index sin 'id' válido." }

        val tipoName = obj.optString("tipo", DreamType.NORMAL.name)
        val tipo = DreamType.entries.firstOrNull { it.name.equals(tipoName, ignoreCase = true) }
            ?: DreamType.NORMAL

        val syncName = obj.optString("syncStatus", SyncStatus.PENDING.name)
        val syncStatus = SyncStatus.entries.firstOrNull { it.name.equals(syncName, ignoreCase = true) }
            ?: SyncStatus.PENDING

        val emocionesArray = obj.optJSONArray("emociones")
        val emociones = buildList {
            if (emocionesArray != null) {
                for (j in 0 until emocionesArray.length()) {
                    val emotionName = emocionesArray.optString(j)
                    DreamEmotion.entries.firstOrNull { it.name.equals(emotionName, ignoreCase = true) }
                        ?.let { add(it) }
                }
            }
        }.distinct()

        val createdAt = obj.optLong("createdAt", defaultTime)
        val updatedAt = obj.optLong("updatedAt", createdAt)
        val fechaHora = obj.optLong("fechaHora", createdAt)

        return Dream(
            id = id,
            titulo = obj.optString("titulo", ""),
            relato = obj.optString("relato", ""),
            fechaHora = fechaHora,
            tipo = tipo,
            customType = obj.optString("customType", "").trim(),
            emociones = emociones,
            customEmotions = parseStringArray(obj.optJSONArray("customEmotions")),
            intensidad = obj.optInt("intensidad", 3).coerceIn(1, 5),
            claridad = obj.optInt("claridad", 3).coerceIn(1, 5),
            etiquetas = parseStringArray(obj.optJSONArray("etiquetas")),
            personas = parseStringArray(obj.optJSONArray("personas")),
            lugares = parseStringArray(obj.optJSONArray("lugares")),
            calidadSueno = obj.optInt("calidadSueno", 3).coerceIn(1, 5),
            notas = obj.optString("notas", ""),
            createdAt = createdAt,
            updatedAt = updatedAt,
            deleted = obj.optBoolean("deleted", false),
            syncStatus = syncStatus
        )
    }

    private fun parseStringArray(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optString(i).trim()
                if (item.isNotEmpty()) add(item)
            }
        }.distinct()
    }
}
