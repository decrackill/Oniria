package com.example.data.local

import com.example.domain.model.AmbientSoundscape
import com.example.domain.model.MeditationContent
import com.example.domain.model.MeditationMode
import com.example.domain.model.MeditationSessionRecord
import com.example.domain.model.SyncStatus
import org.json.JSONArray
import org.json.JSONObject

object MeditationJsonSerializer {

    fun sessionToSyncJsonObject(session: MeditationSessionRecord): JSONObject = JSONObject().apply {
        put("id", session.id)
        put("type", session.mode.name)
        put("startedAt", session.startedAtMillis)
        put("durationSeconds", session.completedSeconds)
        put("updatedAt", session.updatedAtMillis)
        put("deleted", session.deleted)
    }

    fun toSyncPayloadJson(sessions: List<MeditationSessionRecord>): String {
        val root = JSONObject()
        val array = JSONArray()
        sessions.forEach { array.put(sessionToSyncJsonObject(it)) }
        root.put("sessions", array)
        return root.toString()
    }

    fun parseSyncResponseJson(jsonString: String): Result<List<MeditationSessionRecord>> = runCatching {
        val trimmed = jsonString.trim()
        require(trimmed.isNotEmpty()) { "Respuesta vacía del servidor en /meditations." }
        val root = JSONObject(trimmed)
        require(root.has("sessions")) { "La respuesta del servidor no contiene la clave 'sessions'." }
        val array = root.getJSONArray("sessions")
        val now = System.currentTimeMillis()
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                add(parseSessionObject(obj, index = i, defaultTime = now))
            }
        }
    }

    private fun parseSessionObject(
        obj: JSONObject,
        index: Int,
        defaultTime: Long
    ): MeditationSessionRecord {
        val id = obj.optString("id").trim()
        require(id.isNotEmpty()) { "Sesión en posición $index sin 'id' válido." }

        val typeRaw = obj.optString("type", MeditationMode.BREATHING_4_6.name).trim()
        val mode = MeditationMode.entries.firstOrNull {
            it.name.equals(typeRaw, ignoreCase = true)
        } ?: MeditationMode.BREATHING_4_6

        val startedAt = obj.optLong("startedAt", defaultTime)
        val durationSeconds = obj.optInt("durationSeconds", 0).coerceAtLeast(0)
        val completedAt = startedAt + durationSeconds * 1_000L
        val updatedAt = obj.optLong("updatedAt", completedAt)
        val deleted = obj.optBoolean("deleted", false)

        val wholeMinutes = durationSeconds / 60
        val inferredDurationMinutes = if (
            durationSeconds > 0 &&
            durationSeconds % 60 == 0 &&
            wholeMinutes in MeditationContent.AVAILABLE_DURATIONS_MINUTES
        ) {
            wholeMinutes
        } else {
            MeditationContent.FREE_DURATION_MINUTES
        }

        return MeditationSessionRecord(
            id = id,
            mode = mode,
            soundscape = AmbientSoundscape.SOFT_RAIN,
            durationMinutes = inferredDurationMinutes,
            completedSeconds = durationSeconds,
            startedAtMillis = startedAt,
            completedAtMillis = completedAt,
            updatedAtMillis = updatedAt,
            deleted = deleted,
            syncStatus = SyncStatus.SYNCED
        )
    }
}
