package com.example.data.local

import android.content.Context
import com.example.data.preferences.LucidNightRepository
import com.example.data.preferences.RealityCheckRepository
import com.example.data.preferences.SleepSoundRepository
import com.example.domain.model.AmbientSoundscape
import com.example.domain.model.Dream
import com.example.domain.model.LucidMorningRecord
import com.example.domain.model.LucidNightConfig
import com.example.domain.model.MeditationContent
import com.example.domain.model.MeditationMode
import com.example.domain.model.MeditationSessionRecord
import com.example.domain.model.RealityCheckAwareness
import com.example.domain.model.RealityCheckChallenge
import com.example.domain.model.RealityCheckConfig
import com.example.domain.model.RealityCheckLog
import com.example.domain.model.SleepSoundCategory
import com.example.domain.model.SleepSoundEvent
import com.example.domain.model.SyncStatus
import com.example.ui.util.formatShortTimestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class FullBackupImportResult(
    val dreamsImported: Int,
    val dreamsSkipped: Int,
    val meditationsImported: Int,
    val morningRecordsImported: Int,
    val realityLogsImported: Int,
    val attachmentsRestored: Int
)

class OniriaFullBackupManager(
    private val context: Context,
    private val dreamDao: DreamDao,
    private val meditationSessionDao: MeditationSessionDao,
    private val lucidNightRepository: LucidNightRepository,
    private val realityCheckRepository: RealityCheckRepository,
    private val sleepSoundRepository: SleepSoundRepository? = null,
    private val customDreamTypeDao: CustomDreamTypeDao? = null
) {

    suspend fun exportAllToZip(
        outputStream: OutputStream,
        includeSleepSoundClips: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val activeDreams = dreamDao.getAllDreamsIncludingDeleted()
            .filter { !it.deleted }
            .map { it.toDomain() }
            .sortedByDescending { it.fechaHora }

        val customDreamTypes = customDreamTypeDao?.getAll()?.map { it.toDomain() }.orEmpty()

        val activeMeditations = meditationSessionDao.getAllIncludingDeleted()
            .filter { !it.deleted }
            .map { it.toDomain() }
            .sortedByDescending { it.completedAtMillis }

        val lucidConfig = lucidNightRepository.getConfig()
        val morningRecords = realityCheckRepository.getAllMorningRecords()
        val realityConfig = realityCheckRepository.getConfig()
        val realityChallenges = realityCheckRepository.getChallenges()
        val realityLogs = realityCheckRepository.getAllCompletedLogs()
        val sleepSoundEvents = if (includeSleepSoundClips) {
            sleepSoundRepository?.getAllEvents().orEmpty()
        } else {
            emptyList()
        }

        val now = System.currentTimeMillis()
        val dreamsJson = DreamJsonSerializer.exportToJson(activeDreams, customDreamTypes)
        val dreamsMarkdown = buildDreamsMarkdown(activeDreams, now)
        val meditationsJson = buildMeditationsJson(activeMeditations, now)
        val lucidNightJson = buildLucidNightJson(
            lucidConfig = lucidConfig,
            morningRecords = morningRecords,
            realityConfig = realityConfig,
            realityChallenges = realityChallenges,
            realityLogs = realityLogs,
            exportedAtMillis = now
        )
        val sleepSoundsJson = if (includeSleepSoundClips) {
            buildSleepSoundsJson(sleepSoundEvents, now)
        } else {
            null
        }
        val readmeText = buildReadmeText(
            exportedAtMillis = now,
            dreamsCount = activeDreams.size,
            meditationsCount = activeMeditations.size,
            morningCount = morningRecords.size,
            realityLogsCount = realityLogs.size,
            sleepSoundClipsCount = sleepSoundEvents.size,
            sleepSoundIncluded = includeSleepSoundClips
        )

        ZipOutputStream(BufferedOutputStream(outputStream), Charsets.UTF_8).use { zip ->
            writeTextEntry(zip, ENTRY_README, readmeText)
            writeTextEntry(zip, ENTRY_DREAMS_JSON, dreamsJson)
            writeTextEntry(zip, ENTRY_DREAMS_MD, dreamsMarkdown)
            writeTextEntry(zip, ENTRY_MEDITATIONS_JSON, meditationsJson)
            writeTextEntry(zip, ENTRY_LUCID_NIGHT_JSON, lucidNightJson)
            if (sleepSoundsJson != null) {
                writeTextEntry(zip, ENTRY_SLEEP_SOUNDS_JSON, sleepSoundsJson)
            }

            // Always create attachments directory entry
            zip.putNextEntry(ZipEntry("$ENTRY_ATTACHMENTS_DIR/"))
            zip.closeEntry()

            val attachmentDirs = buildList {
                add(PENDING_DICTATION_SUBDIR to File(context.filesDir, PENDING_DICTATION_SUBDIR))
                add(ATTACHMENTS_SUBDIR to File(context.filesDir, ATTACHMENTS_SUBDIR))
                if (includeSleepSoundClips) {
                    add(
                        SleepSoundRepository.CLIPS_SUBDIR to File(
                            context.filesDir,
                            SleepSoundRepository.CLIPS_SUBDIR
                        )
                    )
                }
            }
            attachmentDirs.forEach { (subdirName, dir) ->
                if (dir.exists() && dir.isDirectory) {
                    dir.walkTopDown()
                        .filter { it.isFile && it.length() > 0L }
                        .forEach { file ->
                            val rel = file.relativeTo(dir).invariantSeparatorsPath
                            val entryName = "$ENTRY_ATTACHMENTS_DIR/$subdirName/$rel"
                            zip.putNextEntry(ZipEntry(entryName))
                            file.inputStream().use { input ->
                                input.copyTo(zip)
                            }
                            zip.closeEntry()
                        }
                }
            }
        }
    }

    suspend fun createShareableZipFile(includeSleepSoundClips: Boolean = false): File =
        withContext(Dispatchers.IO) {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(exportDir, "oniria_respaldo_completo.zip")
            outFile.outputStream().use { stream ->
                exportAllToZip(stream, includeSleepSoundClips = includeSleepSoundClips)
            }
            outFile
        }

    suspend fun importAllFromZip(inputStream: InputStream): Result<FullBackupImportResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                var dreamsJsonText: String? = null
                var meditationsJsonText: String? = null
                var lucidNightJsonText: String? = null
                var sleepSoundsJsonText: String? = null
                var attachmentsRestored = 0

                val pendingDir = File(context.filesDir, PENDING_DICTATION_SUBDIR).apply { mkdirs() }
                val attachmentsDir = File(context.filesDir, ATTACHMENTS_SUBDIR).apply { mkdirs() }
                val sleepClipsDir = File(context.filesDir, SleepSoundRepository.CLIPS_SUBDIR).apply { mkdirs() }

                ZipInputStream(BufferedInputStream(inputStream), Charsets.UTF_8).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        val name = entry.name.replace('\\', '/').trimStart('/')
                        if (!entry.isDirectory) {
                            when {
                                name.equals(ENTRY_DREAMS_JSON, ignoreCase = true) ||
                                    name.equals("suenos.json", ignoreCase = true) -> {
                                    dreamsJsonText = zip.readBytes().toString(Charsets.UTF_8)
                                }
                                name.equals(ENTRY_MEDITATIONS_JSON, ignoreCase = true) -> {
                                    meditationsJsonText = zip.readBytes().toString(Charsets.UTF_8)
                                }
                                name.equals(ENTRY_LUCID_NIGHT_JSON, ignoreCase = true) -> {
                                    lucidNightJsonText = zip.readBytes().toString(Charsets.UTF_8)
                                }
                                name.equals(ENTRY_SLEEP_SOUNDS_JSON, ignoreCase = true) -> {
                                    sleepSoundsJsonText = zip.readBytes().toString(Charsets.UTF_8)
                                }
                                name.startsWith("$ENTRY_ATTACHMENTS_DIR/", ignoreCase = true) -> {
                                    val subPath = name.substringAfter("$ENTRY_ATTACHMENTS_DIR/")
                                    if (subPath.isNotBlank()) {
                                        val (baseDir, relPath) = when {
                                            subPath.startsWith("$PENDING_DICTATION_SUBDIR/") ->
                                                pendingDir to subPath.substringAfter("$PENDING_DICTATION_SUBDIR/")
                                            subPath.startsWith("$ATTACHMENTS_SUBDIR/") ->
                                                attachmentsDir to subPath.substringAfter("$ATTACHMENTS_SUBDIR/")
                                            subPath.startsWith("${SleepSoundRepository.CLIPS_SUBDIR}/") ->
                                                sleepClipsDir to subPath.substringAfter("${SleepSoundRepository.CLIPS_SUBDIR}/")
                                            else -> attachmentsDir to subPath
                                        }
                                        if (relPath.isNotBlank()) {
                                            val targetFile = File(baseDir, relPath)
                                            val baseCanonical = baseDir.canonicalPath + File.separator
                                            if (targetFile.canonicalPath.startsWith(baseCanonical)) {
                                                targetFile.parentFile?.mkdirs()
                                                targetFile.outputStream().use { out ->
                                                    zip.copyTo(out)
                                                }
                                                attachmentsRestored++
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        zip.closeEntry()
                    }
                }

                var dreamsImported = 0
                var dreamsSkipped = 0
                dreamsJsonText?.let { raw ->
                    val parsedCustomTypes = DreamJsonSerializer.parseCustomDreamTypesFromJson(raw)
                    if (parsedCustomTypes.isNotEmpty() && customDreamTypeDao != null) {
                        val existingNames = customDreamTypeDao.getAll()
                            .map { it.name.lowercase() }
                            .toMutableSet()
                        val newTypes = parsedCustomTypes.filter {
                            existingNames.add(it.name.trim().lowercase())
                        }.map { CustomDreamTypeEntity.fromDomain(it) }
                        if (newTypes.isNotEmpty()) {
                            customDreamTypeDao.upsertAll(newTypes)
                        }
                    }
                    val parsedDreams = DreamJsonSerializer.importFromJson(raw).getOrThrow()
                        .filter { !it.deleted }
                    val existingById = dreamDao.getAllDreamsIncludingDeleted().associateBy { it.id }
                    val toUpsert = ArrayList<DreamEntity>()
                    val seenIds = HashSet<String>()
                    parsedDreams.forEach { imported ->
                        if (seenIds.add(imported.id)) {
                            val existing = existingById[imported.id]
                            if (existing == null || imported.updatedAt > existing.updatedAt) {
                                toUpsert.add(
                                    imported.copy(syncStatus = SyncStatus.PENDING).toEntity()
                                )
                                dreamsImported++
                            } else {
                                dreamsSkipped++
                            }
                        } else {
                            dreamsSkipped++
                        }
                    }
                    if (toUpsert.isNotEmpty()) {
                        dreamDao.upsertDreams(toUpsert)
                    }
                }

                var meditationsImported = 0
                meditationsJsonText?.let { raw ->
                    val parsedSessions = parseMeditationsJson(raw).filter { !it.deleted }
                    val existingById = meditationSessionDao.getAllIncludingDeleted().associateBy { it.id }
                    val toUpsert = ArrayList<MeditationSessionEntity>()
                    val seenIds = HashSet<String>()
                    parsedSessions.forEach { imported ->
                        if (seenIds.add(imported.id)) {
                            val existing = existingById[imported.id]
                            if (existing == null || imported.updatedAtMillis > existing.updatedAtMillis) {
                                toUpsert.add(
                                    MeditationSessionEntity.fromDomain(
                                        imported.copy(syncStatus = SyncStatus.PENDING)
                                    )
                                )
                                meditationsImported++
                            }
                        }
                    }
                    if (toUpsert.isNotEmpty()) {
                        meditationSessionDao.insertAll(toUpsert)
                    }
                }

                var morningImported = 0
                var realityLogsImported = 0
                lucidNightJsonText?.let { raw ->
                    val root = JSONObject(raw)
                    root.optJSONObject("configuracion")?.let { cfgObj ->
                        lucidNightRepository.updateConfig { current ->
                            current.copy(
                                sleepLatencyMinutes = cfgObj.optInt("sleepLatencyMinutes", current.sleepLatencyMinutes),
                                firstDelayMinutes = cfgObj.optInt("firstDelayMinutes", current.firstDelayMinutes),
                                maxWakeups = cfgObj.optInt("maxWakeups", current.maxWakeups),
                                snoozeMinutes = cfgObj.optInt("snoozeMinutes", current.snoozeMinutes),
                                finalWakeHour = cfgObj.optInt("finalWakeHour", current.finalWakeHour),
                                finalWakeMinute = cfgObj.optInt("finalWakeMinute", current.finalWakeMinute)
                            )
                        }
                    }

                    root.optJSONArray("registros_manana")?.let { morningArray ->
                        val records = parseMorningRecords(morningArray)
                        morningImported = realityCheckRepository.importMorningRecordsIfMissing(records)
                    }

                    root.optJSONObject("pruebas_realidad")?.let { rcObj ->
                        rcObj.optJSONObject("configuracion")?.let { rcCfg ->
                            realityCheckRepository.updateConfig { current ->
                                current.copy(
                                    enabled = rcCfg.optBoolean("enabled", current.enabled),
                                    dailyCount = rcCfg.optInt("dailyCount", current.dailyCount),
                                    startHour = rcCfg.optInt("startHour", current.startHour),
                                    startMinute = rcCfg.optInt("startMinute", current.startMinute),
                                    endHour = rcCfg.optInt("endHour", current.endHour),
                                    endMinute = rcCfg.optInt("endMinute", current.endMinute),
                                    sleepModeEnabled = rcCfg.optBoolean("sleepModeEnabled", current.sleepModeEnabled)
                                )
                            }
                        }
                        rcObj.optJSONArray("retos")?.let { challengesArr ->
                            val challenges = parseChallenges(challengesArr)
                            realityCheckRepository.mergeImportedChallenges(challenges)
                        }
                        rcObj.optJSONArray("registros")?.let { logsArr ->
                            val logs = parseRealityLogs(logsArr)
                            realityLogsImported = realityCheckRepository.importCompletedLogsIfMissing(logs)
                        }
                    }
                }

                sleepSoundsJsonText?.let { raw ->
                    val events = parseSleepSoundsJson(raw, sleepClipsDir)
                    sleepSoundRepository?.importEventsIfMissing(events)
                }

                FullBackupImportResult(
                    dreamsImported = dreamsImported,
                    dreamsSkipped = dreamsSkipped,
                    meditationsImported = meditationsImported,
                    morningRecordsImported = morningImported,
                    realityLogsImported = realityLogsImported,
                    attachmentsRestored = attachmentsRestored
                )
            }
        }

    private fun writeTextEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun buildReadmeText(
        exportedAtMillis: Long,
        dreamsCount: Int,
        meditationsCount: Int,
        morningCount: Int,
        realityLogsCount: Int,
        sleepSoundClipsCount: Int,
        sleepSoundIncluded: Boolean
    ): String {
        return buildString {
            appendLine("ONIRIA — RESPALDO COMPLETO")
            appendLine("============================")
            appendLine("Versión del formato: $BACKUP_FORMAT_VERSION")
            appendLine("Fecha de exportación: ${formatShortTimestamp(exportedAtMillis)}")
            appendLine()
            appendLine("Contenido del archivo .zip:")
            appendLine("- LEEME.txt: Descripción y versión del formato de copia.")
            appendLine("- sueños.json: $dreamsCount sueños activos en formato JSON.")
            appendLine("- sueños.md: Diario legible en Markdown (fecha, título, tipo, etiquetas y relato).")
            appendLine("- meditaciones.json: $meditationsCount sesiones activas de meditación.")
            appendLine("- noche_lucida.json: Configuración de Noche lúcida, $morningCount registros de la mañana y $realityLogsCount pruebas de realidad.")
            if (sleepSoundIncluded) {
                appendLine("- sonidos_noche.json: $sleepSoundClipsCount fragmentos de sonido nocturnos (incluidos por elección del usuario).")
            } else {
                appendLine("- Monitor nocturno de sonidos: excluido por privacidad (no seleccionado).")
            }
            appendLine("- adjuntos/: Audios y archivos adjuntos guardados localmente.")
            appendLine()
            appendLine("Privacidad: los registros borrados y el token del servidor han sido excluidos.")
        }
    }

    private fun buildDreamsMarkdown(dreams: List<Dream>, exportedAtMillis: Long): String {
        return buildString {
            appendLine("# Diario de sueños · Oniria")
            appendLine()
            appendLine("_Exportado el ${formatShortTimestamp(exportedAtMillis)}_")
            appendLine()
            if (dreams.isEmpty()) {
                appendLine("No hay sueños activos registrados.")
            } else {
                dreams.forEach { dream ->
                    val title = dream.titulo.ifBlank { "Sueño sin título" }
                    val tags = if (dream.etiquetas.isEmpty()) {
                        "Sin etiquetas"
                    } else {
                        dream.etiquetas.joinToString(", ") { "#$it" }
                    }
                    appendLine("## $title")
                    appendLine()
                    appendLine("- **Fecha:** ${formatShortTimestamp(dream.fechaHora)}")
                    appendLine("- **Tipo:** ${dream.effectiveTypeLabel()}")
                    appendLine("- **Etiquetas:** $tags")
                    appendLine()
                    if (dream.relato.isNotBlank()) {
                        appendLine(dream.relato.trim())
                    } else {
                        appendLine("_(Sin relato escrito)_")
                    }
                    if (dream.notas.isNotBlank()) {
                        appendLine()
                        appendLine("> **Notas:** ${dream.notas.trim()}")
                    }
                    appendLine()
                    appendLine("---")
                    appendLine()
                }
            }
        }
    }

    private fun buildMeditationsJson(
        sessions: List<MeditationSessionRecord>,
        exportedAtMillis: Long
    ): String {
        val root = JSONObject()
        root.put("app", "Oniria")
        root.put("version", BACKUP_FORMAT_VERSION)
        root.put("exportedAt", exportedAtMillis)
        val array = JSONArray()
        sessions.forEach { s ->
            array.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("type", s.mode.name)
                    put("soundscape", s.soundscape.name)
                    put("durationMinutes", s.durationMinutes)
                    put("completedSeconds", s.completedSeconds)
                    put("startedAt", s.startedAtMillis)
                    put("completedAt", s.completedAtMillis)
                    put("updatedAt", s.updatedAtMillis)
                    put("deleted", false)
                }
            )
        }
        root.put("sessions", array)
        return root.toString(2)
    }

    private fun buildLucidNightJson(
        lucidConfig: LucidNightConfig,
        morningRecords: List<LucidMorningRecord>,
        realityConfig: RealityCheckConfig,
        realityChallenges: List<RealityCheckChallenge>,
        realityLogs: List<RealityCheckLog>,
        exportedAtMillis: Long
    ): String {
        val root = JSONObject()
        root.put("app", "Oniria")
        root.put("version", BACKUP_FORMAT_VERSION)
        root.put("exportedAt", exportedAtMillis)

        root.put(
            "configuracion",
            JSONObject().apply {
                put("sleepLatencyMinutes", lucidConfig.sleepLatencyMinutes)
                put("firstDelayMinutes", lucidConfig.firstDelayMinutes)
                put("maxWakeups", lucidConfig.maxWakeups)
                put("cycleIntervalMinutes", lucidConfig.cycleIntervalMinutes)
                put("snoozeMinutes", lucidConfig.snoozeMinutes)
                put("finalWakeHour", lucidConfig.finalWakeHour)
                put("finalWakeMinute", lucidConfig.finalWakeMinute)
            }
        )

        val morningArray = JSONArray()
        morningRecords.forEach { rec ->
            morningArray.put(
                JSONObject().apply {
                    put("id", rec.id)
                    put("nightStartMillis", rec.nightStartMillis)
                    put("recordedAtMillis", rec.recordedAtMillis)
                    put("wakeupCount", rec.wakeupCount)
                    put("recallNotes", rec.recallNotes)
                    put("summary", rec.summary)
                }
            )
        }
        root.put("registros_manana", morningArray)

        val rcRoot = JSONObject().apply {
            put(
                "configuracion",
                JSONObject().apply {
                    put("enabled", realityConfig.enabled)
                    put("dailyCount", realityConfig.dailyCount)
                    put("startHour", realityConfig.startHour)
                    put("startMinute", realityConfig.startMinute)
                    put("endHour", realityConfig.endHour)
                    put("endMinute", realityConfig.endMinute)
                    put("sleepModeEnabled", realityConfig.sleepModeEnabled)
                }
            )
            put(
                "retos",
                JSONArray().apply {
                    realityChallenges.forEach { ch ->
                        put(
                            JSONObject().apply {
                                put("id", ch.id)
                                put("text", ch.text)
                                put("isDefault", ch.isDefault)
                            }
                        )
                    }
                }
            )
            put(
                "registros",
                JSONArray().apply {
                    realityLogs.forEach { log ->
                        put(
                            JSONObject().apply {
                                put("id", log.id)
                                put("challengeId", log.challengeId)
                                put("challengeText", log.challengeText)
                                put("scheduledAtMillis", log.scheduledAtMillis)
                                put("respondedAtMillis", log.respondedAtMillis)
                                put("awareness", log.awareness.name)
                                put("completed", log.completed)
                            }
                        )
                    }
                }
            )
        }
        root.put("pruebas_realidad", rcRoot)

        return root.toString(2)
    }

    private fun parseMeditationsJson(raw: String): List<MeditationSessionRecord> {
        val root = JSONObject(raw)
        val array = root.optJSONArray("sessions") ?: return emptyList()
        val now = System.currentTimeMillis()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                if (id.isEmpty()) continue
                val mode = MeditationMode.entries.firstOrNull {
                    it.name.equals(obj.optString("type"), ignoreCase = true)
                } ?: MeditationMode.BREATHING_4_6
                val soundscape = AmbientSoundscape.entries.firstOrNull {
                    it.name.equals(obj.optString("soundscape"), ignoreCase = true)
                } ?: AmbientSoundscape.SOFT_RAIN
                val startedAt = obj.optLong("startedAt", now)
                val durationSeconds = obj.optInt("durationSeconds", obj.optInt("completedSeconds", 0))
                    .coerceAtLeast(0)
                val completedAt = obj.optLong("completedAt", startedAt + durationSeconds * 1000L)
                val updatedAt = obj.optLong("updatedAt", completedAt)
                val durationMinutes = obj.optInt("durationMinutes", MeditationContent.FREE_DURATION_MINUTES)
                val deleted = obj.optBoolean("deleted", false)
                add(
                    MeditationSessionRecord(
                        id = id,
                        mode = mode,
                        soundscape = soundscape,
                        durationMinutes = durationMinutes,
                        completedSeconds = durationSeconds,
                        startedAtMillis = startedAt,
                        completedAtMillis = completedAt,
                        updatedAtMillis = updatedAt,
                        deleted = deleted,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }
    }

    private fun parseMorningRecords(array: JSONArray): List<LucidMorningRecord> {
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                if (id.isEmpty()) continue
                add(
                    LucidMorningRecord(
                        id = id,
                        nightStartMillis = obj.optLong("nightStartMillis", 0L),
                        recordedAtMillis = obj.optLong("recordedAtMillis", System.currentTimeMillis()),
                        wakeupCount = obj.optInt("wakeupCount", 0),
                        recallNotes = obj.optString("recallNotes", ""),
                        summary = obj.optString("summary", "Registro de la mañana")
                    )
                )
            }
        }
    }

    private fun parseChallenges(array: JSONArray): List<RealityCheckChallenge> {
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val text = obj.optString("text").trim()
                if (id.isNotEmpty() && text.isNotEmpty()) {
                    add(
                        RealityCheckChallenge(
                            id = id,
                            text = text,
                            isDefault = obj.optBoolean("isDefault", false)
                        )
                    )
                }
            }
        }
    }

    private fun parseRealityLogs(array: JSONArray): List<RealityCheckLog> {
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                if (id.isEmpty()) continue
                val awareness = RealityCheckAwareness.entries.firstOrNull {
                    it.name.equals(obj.optString("awareness"), ignoreCase = true)
                } ?: RealityCheckAwareness.ATTENTIVE
                add(
                    RealityCheckLog(
                        id = id,
                        challengeId = obj.optString("challengeId", ""),
                        challengeText = obj.optString("challengeText", ""),
                        scheduledAtMillis = obj.optLong("scheduledAtMillis", 0L),
                        respondedAtMillis = obj.optLong("respondedAtMillis", System.currentTimeMillis()),
                        awareness = awareness,
                        completed = obj.optBoolean("completed", true)
                    )
                )
            }
        }
    }

    private fun buildSleepSoundsJson(
        events: List<SleepSoundEvent>,
        exportedAtMillis: Long
    ): String {
        val root = JSONObject()
        root.put("app", "Oniria")
        root.put("version", BACKUP_FORMAT_VERSION)
        root.put("exportedAt", exportedAtMillis)
        val array = JSONArray()
        events.forEach { ev ->
            array.put(
                JSONObject().apply {
                    put("id", ev.id)
                    put("recordedAtMillis", ev.recordedAtMillis)
                    put("durationSeconds", ev.durationSeconds)
                    put("categoryId", ev.category.id)
                    put("yamnetLabel", ev.yamnetLabel)
                    put("confidence", ev.confidence.toDouble())
                    put("peakDb", ev.peakDb.toDouble())
                    put("fileName", File(ev.audioFilePath).name)
                    put("starred", ev.starred)
                    put("fileSizeBytes", ev.fileSizeBytes)
                }
            )
        }
        root.put("events", array)
        return root.toString(2)
    }

    private fun parseSleepSoundsJson(raw: String, clipsDir: File): List<SleepSoundEvent> {
        val root = JSONObject(raw)
        val array = root.optJSONArray("events") ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                if (id.isEmpty()) continue
                val fileName = obj.optString("fileName").trim()
                val localPath = if (fileName.isNotEmpty()) {
                    File(clipsDir, File(fileName).name).absolutePath
                } else {
                    ""
                }
                add(
                    SleepSoundEvent(
                        id = id,
                        recordedAtMillis = obj.optLong("recordedAtMillis", System.currentTimeMillis()),
                        durationSeconds = obj.optInt("durationSeconds", 15),
                        category = SleepSoundCategory.fromId(obj.optString("categoryId")),
                        yamnetLabel = obj.optString("yamnetLabel", "Desconocido"),
                        confidence = obj.optDouble("confidence", 0.0).toFloat(),
                        peakDb = obj.optDouble("peakDb", -35.0).toFloat(),
                        audioFilePath = localPath,
                        starred = obj.optBoolean("starred", false),
                        fileSizeBytes = obj.optLong("fileSizeBytes", 0L).coerceAtLeast(0L)
                    )
                )
            }
        }
    }

    companion object {
        const val BACKUP_FORMAT_VERSION = 1

        const val ENTRY_README = "LEEME.txt"
        const val ENTRY_DREAMS_JSON = "sueños.json"
        const val ENTRY_DREAMS_MD = "sueños.md"
        const val ENTRY_MEDITATIONS_JSON = "meditaciones.json"
        const val ENTRY_LUCID_NIGHT_JSON = "noche_lucida.json"
        const val ENTRY_SLEEP_SOUNDS_JSON = "sonidos_noche.json"
        const val ENTRY_ATTACHMENTS_DIR = "adjuntos"

        private const val PENDING_DICTATION_SUBDIR = "pending_dictation"
        private const val ATTACHMENTS_SUBDIR = "attachments"
    }
}
