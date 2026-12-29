package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.local.LucidMorningRecordEntity
import com.example.data.local.RealityCheckDao
import com.example.data.local.RealityCheckLogEntity
import com.example.domain.model.LucidMorningRecord
import com.example.domain.model.PendingRealityCheckPrompt
import com.example.domain.model.RealityCheckAwareness
import com.example.domain.model.RealityCheckChallenge
import com.example.domain.model.RealityCheckConfig
import com.example.domain.model.RealityCheckDefaults
import com.example.domain.model.RealityCheckLog
import com.example.domain.model.RealityCheckPlanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.realityCheckDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "oniria_reality_checks"
)

class RealityCheckRepository(
    private val context: Context,
    private val dao: RealityCheckDao
) {

    private object Keys {
        val ENABLED = booleanPreferencesKey("rc_enabled")
        val DAILY_COUNT = intPreferencesKey("rc_daily_count")
        val START_HOUR = intPreferencesKey("rc_start_hour")
        val START_MINUTE = intPreferencesKey("rc_start_minute")
        val END_HOUR = intPreferencesKey("rc_end_hour")
        val END_MINUTE = intPreferencesKey("rc_end_minute")
        val SLEEP_MODE_ENABLED = booleanPreferencesKey("rc_sleep_mode_enabled")

        val CHALLENGES_JSON = stringPreferencesKey("rc_challenges_json")
        val LAST_CHALLENGE_ID = stringPreferencesKey("rc_last_challenge_id")
        val SCHEDULE_DAY_KEY = stringPreferencesKey("rc_schedule_day_key")
        val SCHEDULE_TIMES_CSV = stringPreferencesKey("rc_schedule_times_csv")

        val PENDING_CHALLENGE_ID = stringPreferencesKey("rc_pending_challenge_id")
        val PENDING_CHALLENGE_TEXT = stringPreferencesKey("rc_pending_challenge_text")
        val PENDING_SCHEDULED_AT = longPreferencesKey("rc_pending_scheduled_at")
    }

    val configFlow: Flow<RealityCheckConfig> = context.realityCheckDataStore.data.map { prefs ->
        parseConfig(prefs)
    }

    val challengesFlow: Flow<List<RealityCheckChallenge>> = context.realityCheckDataStore.data.map { prefs ->
        parseChallenges(prefs[Keys.CHALLENGES_JSON])
    }

    val todayScheduleFlow: Flow<List<Long>> = context.realityCheckDataStore.data.map { prefs ->
        val savedDay = prefs[Keys.SCHEDULE_DAY_KEY].orEmpty()
        val today = RealityCheckPlanner.dayIdentifier(System.currentTimeMillis())
        if (savedDay == today) {
            parseTimesCsv(prefs[Keys.SCHEDULE_TIMES_CSV])
        } else {
            emptyList()
        }
    }

    val pendingPromptFlow: Flow<PendingRealityCheckPrompt?> = context.realityCheckDataStore.data.map { prefs ->
        val text = prefs[Keys.PENDING_CHALLENGE_TEXT].orEmpty()
        if (text.isBlank()) {
            null
        } else {
            PendingRealityCheckPrompt(
                challengeId = prefs[Keys.PENDING_CHALLENGE_ID].orEmpty(),
                challengeText = text,
                scheduledAtMillis = prefs[Keys.PENDING_SCHEDULED_AT] ?: System.currentTimeMillis()
            )
        }
    }

    val completedLogsFlow: Flow<List<RealityCheckLog>> = dao.observeCompletedLogs()
        .map { entities -> entities.map { it.toDomain() } }
        .flowOn(Dispatchers.Default)

    val morningRecordsFlow: Flow<List<LucidMorningRecord>> = dao.observeMorningRecords()
        .map { entities -> entities.map { it.toDomain() } }
        .flowOn(Dispatchers.Default)

    suspend fun getConfig(): RealityCheckConfig = configFlow.first()

    suspend fun getChallenges(): List<RealityCheckChallenge> = challengesFlow.first()

    suspend fun getLastChallengeId(): String? = context.realityCheckDataStore.data.first()[Keys.LAST_CHALLENGE_ID]

    suspend fun getPendingPrompt(): PendingRealityCheckPrompt? = pendingPromptFlow.first()

    suspend fun getAllCompletedLogs(): List<RealityCheckLog> = withContext(Dispatchers.IO) {
        dao.getAllLogs().map { it.toDomain() }.filter { it.completed }
    }

    suspend fun getAllMorningRecords(): List<LucidMorningRecord> = withContext(Dispatchers.IO) {
        dao.getAllMorningRecords().map { it.toDomain() }
    }

    suspend fun updateConfig(transform: (RealityCheckConfig) -> RealityCheckConfig): RealityCheckConfig {
        var updatedValue = RealityCheckConfig()
        context.realityCheckDataStore.edit { prefs ->
            val current = parseConfig(prefs)
            val updated = sanitizeConfig(transform(current))
            prefs[Keys.ENABLED] = updated.enabled
            prefs[Keys.DAILY_COUNT] = updated.dailyCount
            prefs[Keys.START_HOUR] = updated.startHour
            prefs[Keys.START_MINUTE] = updated.startMinute
            prefs[Keys.END_HOUR] = updated.endHour
            prefs[Keys.END_MINUTE] = updated.endMinute
            prefs[Keys.SLEEP_MODE_ENABLED] = updated.sleepModeEnabled
            updatedValue = updated
        }
        return updatedValue
    }

    suspend fun saveTodaySchedule(dayKey: String, timesMillis: List<Long>) {
        context.realityCheckDataStore.edit { prefs ->
            prefs[Keys.SCHEDULE_DAY_KEY] = dayKey
            prefs[Keys.SCHEDULE_TIMES_CSV] = timesMillis.joinToString(",")
        }
    }

    suspend fun getScheduleForDayIfPresent(dayKey: String): List<Long>? {
        val prefs = context.realityCheckDataStore.data.first()
        return if (prefs[Keys.SCHEDULE_DAY_KEY] == dayKey) {
            parseTimesCsv(prefs[Keys.SCHEDULE_TIMES_CSV])
        } else {
            null
        }
    }

    suspend fun clearTodaySchedule() {
        context.realityCheckDataStore.edit { prefs ->
            prefs.remove(Keys.SCHEDULE_DAY_KEY)
            prefs.remove(Keys.SCHEDULE_TIMES_CSV)
        }
    }

    suspend fun pickAndRecordNextChallenge(): RealityCheckChallenge {
        var chosen: RealityCheckChallenge = RealityCheckDefaults.DEFAULT_CHALLENGES.first()
        context.realityCheckDataStore.edit { prefs ->
            val pool = parseChallenges(prefs[Keys.CHALLENGES_JSON])
            val lastId = prefs[Keys.LAST_CHALLENGE_ID]
            chosen = RealityCheckPlanner.pickNextChallenge(pool, lastId)
            prefs[Keys.LAST_CHALLENGE_ID] = chosen.id
        }
        return chosen
    }

    suspend fun savePendingPrompt(prompt: PendingRealityCheckPrompt) {
        context.realityCheckDataStore.edit { prefs ->
            prefs[Keys.PENDING_CHALLENGE_ID] = prompt.challengeId
            prefs[Keys.PENDING_CHALLENGE_TEXT] = prompt.challengeText
            prefs[Keys.PENDING_SCHEDULED_AT] = prompt.scheduledAtMillis
        }
    }

    suspend fun clearPendingPrompt() {
        context.realityCheckDataStore.edit { prefs ->
            prefs.remove(Keys.PENDING_CHALLENGE_ID)
            prefs.remove(Keys.PENDING_CHALLENGE_TEXT)
            prefs.remove(Keys.PENDING_SCHEDULED_AT)
        }
    }

    suspend fun addChallenge(text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        context.realityCheckDataStore.edit { prefs ->
            val current = parseChallenges(prefs[Keys.CHALLENGES_JSON])
            if (current.any { it.text.equals(cleaned, ignoreCase = true) }) return@edit
            val updated = current + RealityCheckChallenge(
                id = "rc_custom_${UUID.randomUUID()}",
                text = cleaned,
                isDefault = false
            )
            prefs[Keys.CHALLENGES_JSON] = serializeChallenges(updated)
        }
    }

    suspend fun updateChallenge(id: String, newText: String) {
        val cleaned = newText.trim()
        if (cleaned.isEmpty()) return
        context.realityCheckDataStore.edit { prefs ->
            val current = parseChallenges(prefs[Keys.CHALLENGES_JSON])
            val updated = current.map { challenge ->
                if (challenge.id == id) challenge.copy(text = cleaned) else challenge
            }
            prefs[Keys.CHALLENGES_JSON] = serializeChallenges(updated)
        }
    }

    suspend fun deleteChallenge(id: String) {
        context.realityCheckDataStore.edit { prefs ->
            val current = parseChallenges(prefs[Keys.CHALLENGES_JSON])
            val updated = current.filterNot { it.id == id }
            if (updated.isNotEmpty()) {
                prefs[Keys.CHALLENGES_JSON] = serializeChallenges(updated)
            }
        }
    }

    suspend fun restoreDefaultChallenges() {
        context.realityCheckDataStore.edit { prefs ->
            val current = parseChallenges(prefs[Keys.CHALLENGES_JSON])
            val existingTexts = current.map { it.text.lowercase() }.toHashSet()
            val merged = current.toMutableList()
            RealityCheckDefaults.DEFAULT_CHALLENGES.forEach { def ->
                if (existingTexts.add(def.text.lowercase())) {
                    merged.add(def)
                }
            }
            prefs[Keys.CHALLENGES_JSON] = serializeChallenges(merged)
        }
    }

    suspend fun resetChallengesToDefaults() {
        context.realityCheckDataStore.edit { prefs ->
            prefs.remove(Keys.CHALLENGES_JSON)
            prefs.remove(Keys.LAST_CHALLENGE_ID)
            prefs.remove(Keys.PENDING_CHALLENGE_ID)
            prefs.remove(Keys.PENDING_CHALLENGE_TEXT)
            prefs.remove(Keys.PENDING_SCHEDULED_AT)
        }
    }

    suspend fun recordCompletedCheck(
        challengeId: String,
        challengeText: String,
        scheduledAtMillis: Long,
        awareness: RealityCheckAwareness,
        respondedAtMillis: Long = System.currentTimeMillis()
    ) = withContext(Dispatchers.IO) {
        val log = RealityCheckLog(
            id = UUID.randomUUID().toString(),
            challengeId = challengeId,
            challengeText = challengeText,
            scheduledAtMillis = scheduledAtMillis,
            respondedAtMillis = respondedAtMillis,
            awareness = awareness,
            completed = true
        )
        dao.insertLog(RealityCheckLogEntity.fromDomain(log))
        clearPendingPrompt()
    }

    suspend fun recordMorningEntry(record: LucidMorningRecord) = withContext(Dispatchers.IO) {
        dao.insertMorningRecord(LucidMorningRecordEntity.fromDomain(record))
    }

    suspend fun mergeImportedChallenges(imported: List<RealityCheckChallenge>) {
        if (imported.isEmpty()) return
        context.realityCheckDataStore.edit { prefs ->
            val current = parseChallenges(prefs[Keys.CHALLENGES_JSON])
            val byId = current.associateBy { it.id }.toMutableMap()
            val existingTexts = current.map { it.text.lowercase() }.toHashSet()
            imported.forEach { candidate ->
                val cleanText = candidate.text.trim()
                if (cleanText.isNotEmpty() && !byId.containsKey(candidate.id) && existingTexts.add(cleanText.lowercase())) {
                    byId[candidate.id] = candidate.copy(text = cleanText)
                }
            }
            prefs[Keys.CHALLENGES_JSON] = serializeChallenges(byId.values.toList())
        }
    }

    suspend fun importCompletedLogsIfMissing(logs: List<RealityCheckLog>): Int = withContext(Dispatchers.IO) {
        if (logs.isEmpty()) return@withContext 0
        val existingIds = dao.getAllLogs().map { it.id }.toHashSet()
        val toInsert = logs
            .filter { it.completed && it.id.isNotBlank() && it.id !in existingIds }
            .distinctBy { it.id }
            .map { RealityCheckLogEntity.fromDomain(it) }
        if (toInsert.isNotEmpty()) {
            dao.insertLogsIfMissing(toInsert)
        }
        toInsert.size
    }

    suspend fun importMorningRecordsIfMissing(records: List<LucidMorningRecord>): Int = withContext(Dispatchers.IO) {
        if (records.isEmpty()) return@withContext 0
        val existingIds = dao.getAllMorningRecords().map { it.id }.toHashSet()
        val toInsert = records
            .filter { it.id.isNotBlank() && it.id !in existingIds }
            .distinctBy { it.id }
            .map { LucidMorningRecordEntity.fromDomain(it) }
        if (toInsert.isNotEmpty()) {
            dao.insertMorningRecordsIfMissing(toInsert)
        }
        toInsert.size
    }

    private fun parseConfig(prefs: Preferences): RealityCheckConfig {
        return sanitizeConfig(
            RealityCheckConfig(
                enabled = prefs[Keys.ENABLED] ?: false,
                dailyCount = prefs[Keys.DAILY_COUNT] ?: RealityCheckConfig.DEFAULT_DAILY_COUNT,
                startHour = prefs[Keys.START_HOUR] ?: RealityCheckConfig.DEFAULT_START_HOUR,
                startMinute = prefs[Keys.START_MINUTE] ?: RealityCheckConfig.DEFAULT_START_MINUTE,
                endHour = prefs[Keys.END_HOUR] ?: RealityCheckConfig.DEFAULT_END_HOUR,
                endMinute = prefs[Keys.END_MINUTE] ?: RealityCheckConfig.DEFAULT_END_MINUTE,
                sleepModeEnabled = prefs[Keys.SLEEP_MODE_ENABLED] ?: false
            )
        )
    }

    private fun sanitizeConfig(config: RealityCheckConfig): RealityCheckConfig {
        val safeStartHour = config.startHour.coerceIn(0, 23)
        val safeStartMin = config.startMinute.coerceIn(0, 59)
        val startTotal = safeStartHour * 60 + safeStartMin

        val rawEndTotal = config.endHour.coerceIn(0, 23) * 60 + config.endMinute.coerceIn(0, 59)
        val clampedEndTotal = rawEndTotal.coerceAtLeast((startTotal + 60).coerceAtMost(23 * 60 + 59))
        return config.copy(
            dailyCount = config.dailyCount.coerceIn(
                RealityCheckConfig.MIN_DAILY_COUNT,
                RealityCheckConfig.MAX_DAILY_COUNT
            ),
            startHour = safeStartHour,
            startMinute = safeStartMin,
            endHour = clampedEndTotal / 60,
            endMinute = clampedEndTotal % 60
        )
    }

    private fun parseChallenges(rawJson: String?): List<RealityCheckChallenge> {
        if (rawJson.isNullOrBlank()) return RealityCheckDefaults.DEFAULT_CHALLENGES
        return runCatching {
            val array = JSONArray(rawJson)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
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
            }.ifEmpty { RealityCheckDefaults.DEFAULT_CHALLENGES }
        }.getOrDefault(RealityCheckDefaults.DEFAULT_CHALLENGES)
    }

    private fun serializeChallenges(list: List<RealityCheckChallenge>): String {
        val array = JSONArray()
        list.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("text", item.text)
                    put("isDefault", item.isDefault)
                }
            )
        }
        return array.toString()
    }

    private fun parseTimesCsv(csv: String?): List<Long> {
        if (csv.isNullOrBlank()) return emptyList()
        return csv.split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .filter { it > 0L }
            .distinct()
            .sorted()
    }
}
