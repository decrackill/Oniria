package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.local.SleepSoundEventDao
import com.example.data.local.SleepSoundEventEntity
import com.example.domain.model.SleepHourBucket
import com.example.domain.model.SleepMonitorSensitivity
import com.example.domain.model.SleepSoundCategory
import com.example.domain.model.SleepSoundCleanupPlan
import com.example.domain.model.SleepSoundCleanupPlanner
import com.example.domain.model.SleepSoundEvent
import com.example.domain.model.SleepSoundMonitorConfig
import com.example.domain.model.SleepSoundRetentionPolicy
import com.example.domain.model.SleepSoundTimelineSummary
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private val Context.sleepSoundDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "oniria_sleep_sound_monitor"
)

class SleepSoundRepository(
    private val context: Context,
    private val dao: SleepSoundEventDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private object Keys {
        val ENABLED = booleanPreferencesKey("sound_monitor_enabled")
        val START_DELAY_MINUTES = intPreferencesKey("sound_monitor_start_delay_minutes")
        val STANDALONE_DELAY_MINUTES = intPreferencesKey("sound_monitor_standalone_delay_minutes")
        val END_TIME_ENABLED = booleanPreferencesKey("sound_monitor_end_time_enabled")
        val END_HOUR = intPreferencesKey("sound_monitor_end_hour")
        val END_MINUTE = intPreferencesKey("sound_monitor_end_minute")
        val AUTO_START_WITH_LUCID_NIGHT = booleanPreferencesKey("sound_monitor_auto_start_lucid_night")
        val SENSITIVITY = stringPreferencesKey("sound_monitor_sensitivity")
        val CLIP_DURATION_SECONDS = intPreferencesKey("sound_monitor_clip_duration_seconds")
        val MIN_PAUSE_SECONDS = intPreferencesKey("sound_monitor_min_pause_seconds")
        val MAX_CLIPS_PER_HOUR = intPreferencesKey("sound_monitor_max_clips_per_hour")
        val MAX_MERGED_CLIP_SECONDS = intPreferencesKey("sound_monitor_max_merged_clip_seconds")
        val MIN_CONFIDENCE = floatPreferencesKey("sound_monitor_min_confidence")
        val RETENTION_POLICY = stringPreferencesKey("sound_monitor_retention_policy")
        val MAX_STORAGE_MB = intPreferencesKey("sound_monitor_max_storage_mb")
        val DELETE_UNMARKED_AFTER_WAKE = booleanPreferencesKey("sound_monitor_delete_unmarked_after_wake")
        val PENDING_WAKE_NIGHT_ENDED_AT = longPreferencesKey("sound_monitor_pending_wake_night_ended_at")
        val PENDING_WAKE_DEADLINE = longPreferencesKey("sound_monitor_pending_wake_deadline")
    }

    val configFlow: Flow<SleepSoundMonitorConfig> = context.sleepSoundDataStore.data
        .map { prefs -> readConfigFromPrefs(prefs) }
        .distinctUntilChanged()
        .flowOn(ioDispatcher)

    /**
     * Kept for non-timeline callers that still consume full history (e.g. statistics off-main).
     * Never observe this directly from the "Noche lúcida" timeline UI; use [summaryFlow] +
     * [getTimelinePage] instead.
     */
    val eventsFlow: Flow<List<SleepSoundEvent>> = dao.observeAll()
        .map { entities -> entities.map { it.toDomain() } }
        .flowOn(ioDispatcher)

    val summaryFlow: Flow<SleepSoundTimelineSummary> = combine(
        dao.observeSummaryTotals(),
        dao.observeCountsByCategory(),
        dao.observeCountsByHour()
    ) { totals, categoryRows, hourRows ->
        val byCategory = LinkedHashMap<SleepSoundCategory, Int>()
        val rawMap = categoryRows.associate { SleepSoundCategory.fromId(it.categoryId) to it.count }
        // Keep stable enum display ordering matching SleepSoundSummaryCalculator
        SleepSoundCategory.entries.forEach { category ->
            val count = rawMap[category] ?: 0
            if (count > 0) {
                byCategory[category] = count
            }
        }
        val hourBuckets = hourRows.map { row ->
            SleepHourBucket(hourOfDay = row.hourOfDay.coerceIn(0, 23), count = row.count)
        }
        SleepSoundTimelineSummary(
            totalCount = totals.totalCount,
            starredCount = totals.starredCount,
            countsByCategory = byCategory,
            countsByHour = hourBuckets
        )
    }
        .distinctUntilChanged()
        .flowOn(ioDispatcher)

    val totalStorageBytesFlow: Flow<Long> = dao.observeSummaryTotals()
        .map { it.totalBytes.coerceAtLeast(0L) }
        .distinctUntilChanged()
        .flowOn(ioDispatcher)

    fun observeFilteredCount(
        selectedCategory: SleepSoundCategory?,
        starredOnly: Boolean
    ): Flow<Int> = dao.observeFilteredCount(
        categoryId = selectedCategory?.id,
        starredOnly = starredOnly
    )
        .distinctUntilChanged()
        .flowOn(ioDispatcher)

    private fun readConfigFromPrefs(prefs: Preferences): SleepSoundMonitorConfig {
        return SleepSoundMonitorConfig(
            enabled = prefs[Keys.ENABLED] ?: false,
            startDelayMinutes = (prefs[Keys.START_DELAY_MINUTES]
                ?: SleepSoundMonitorConfig.DEFAULT_START_DELAY_MINUTES)
                .coerceIn(
                    SleepSoundMonitorConfig.MIN_START_DELAY_MINUTES,
                    SleepSoundMonitorConfig.MAX_START_DELAY_MINUTES
                ),
            standaloneStartDelayMinutes = (prefs[Keys.STANDALONE_DELAY_MINUTES]
                ?: SleepSoundMonitorConfig.DEFAULT_STANDALONE_START_DELAY_MINUTES)
                .coerceIn(
                    SleepSoundMonitorConfig.MIN_STANDALONE_DELAY_MINUTES,
                    SleepSoundMonitorConfig.MAX_STANDALONE_DELAY_MINUTES
                ),
            endTimeEnabled = prefs[Keys.END_TIME_ENABLED] ?: false,
            endHour = (prefs[Keys.END_HOUR] ?: SleepSoundMonitorConfig.DEFAULT_END_HOUR)
                .coerceIn(0, 23),
            endMinute = (prefs[Keys.END_MINUTE] ?: SleepSoundMonitorConfig.DEFAULT_END_MINUTE)
                .coerceIn(0, 59),
            autoStartWithLucidNight = prefs[Keys.AUTO_START_WITH_LUCID_NIGHT] ?: false,
            sensitivity = SleepMonitorSensitivity.fromId(prefs[Keys.SENSITIVITY]),
            clipDurationSeconds = (prefs[Keys.CLIP_DURATION_SECONDS]
                ?: SleepSoundMonitorConfig.DEFAULT_CLIP_DURATION_SECONDS)
                .coerceIn(
                    SleepSoundMonitorConfig.MIN_CLIP_DURATION_SECONDS,
                    SleepSoundMonitorConfig.MAX_CLIP_DURATION_SECONDS
                ),
            minPauseBetweenClipsSeconds = (prefs[Keys.MIN_PAUSE_SECONDS]
                ?: SleepSoundMonitorConfig.DEFAULT_MIN_PAUSE_SECONDS)
                .coerceIn(
                    SleepSoundMonitorConfig.MIN_PAUSE_SECONDS,
                    SleepSoundMonitorConfig.MAX_PAUSE_SECONDS
                ),
            maxClipsPerHour = (prefs[Keys.MAX_CLIPS_PER_HOUR]
                ?: SleepSoundMonitorConfig.DEFAULT_MAX_CLIPS_PER_HOUR)
                .coerceIn(
                    SleepSoundMonitorConfig.MIN_CLIPS_PER_HOUR,
                    SleepSoundMonitorConfig.MAX_CLIPS_PER_HOUR
                ),
            maxMergedClipSeconds = (prefs[Keys.MAX_MERGED_CLIP_SECONDS]
                ?: SleepSoundMonitorConfig.DEFAULT_MAX_MERGED_CLIP_SECONDS)
                .coerceIn(
                    SleepSoundMonitorConfig.MIN_MERGED_CLIP_SECONDS,
                    SleepSoundMonitorConfig.MAX_MERGED_CLIP_SECONDS
                ),
            minConfidence = (prefs[Keys.MIN_CONFIDENCE]
                ?: SleepSoundMonitorConfig.DEFAULT_MIN_CONFIDENCE)
                .coerceIn(0.10f, 0.80f),
            retentionPolicy = SleepSoundRetentionPolicy.fromId(prefs[Keys.RETENTION_POLICY]),
            maxStorageMb = (prefs[Keys.MAX_STORAGE_MB]
                ?: SleepSoundMonitorConfig.DEFAULT_MAX_STORAGE_MB)
                .coerceIn(
                    SleepSoundMonitorConfig.MIN_MAX_STORAGE_MB,
                    SleepSoundMonitorConfig.MAX_MAX_STORAGE_MB
                ),
            deleteUnmarkedAfterWake = prefs[Keys.DELETE_UNMARKED_AFTER_WAKE] ?: false,
            pendingWakeCleanupNightEndedAtMillis = prefs[Keys.PENDING_WAKE_NIGHT_ENDED_AT] ?: 0L,
            pendingWakeCleanupDeadlineMillis = prefs[Keys.PENDING_WAKE_DEADLINE] ?: 0L
        )
    }

    suspend fun getConfig(): SleepSoundMonitorConfig = withContext(ioDispatcher) {
        configFlow.first()
    }

    suspend fun updateConfig(transform: (SleepSoundMonitorConfig) -> SleepSoundMonitorConfig) =
        withContext(ioDispatcher) {
            context.sleepSoundDataStore.edit { prefs ->
                val current = readConfigFromPrefs(prefs)
                val updated = transform(current)
                prefs[Keys.ENABLED] = updated.enabled
                prefs[Keys.START_DELAY_MINUTES] = updated.startDelayMinutes.coerceIn(
                    SleepSoundMonitorConfig.MIN_START_DELAY_MINUTES,
                    SleepSoundMonitorConfig.MAX_START_DELAY_MINUTES
                )
                prefs[Keys.STANDALONE_DELAY_MINUTES] = updated.standaloneStartDelayMinutes.coerceIn(
                    SleepSoundMonitorConfig.MIN_STANDALONE_DELAY_MINUTES,
                    SleepSoundMonitorConfig.MAX_STANDALONE_DELAY_MINUTES
                )
                prefs[Keys.END_TIME_ENABLED] = updated.endTimeEnabled
                prefs[Keys.END_HOUR] = updated.endHour.coerceIn(0, 23)
                prefs[Keys.END_MINUTE] = updated.endMinute.coerceIn(0, 59)
                prefs[Keys.AUTO_START_WITH_LUCID_NIGHT] = updated.autoStartWithLucidNight
                prefs[Keys.SENSITIVITY] = updated.sensitivity.id
                prefs[Keys.CLIP_DURATION_SECONDS] = updated.clipDurationSeconds.coerceIn(
                    SleepSoundMonitorConfig.MIN_CLIP_DURATION_SECONDS,
                    SleepSoundMonitorConfig.MAX_CLIP_DURATION_SECONDS
                )
                prefs[Keys.MIN_PAUSE_SECONDS] = updated.minPauseBetweenClipsSeconds.coerceIn(
                    SleepSoundMonitorConfig.MIN_PAUSE_SECONDS,
                    SleepSoundMonitorConfig.MAX_PAUSE_SECONDS
                )
                prefs[Keys.MAX_CLIPS_PER_HOUR] = updated.maxClipsPerHour.coerceIn(
                    SleepSoundMonitorConfig.MIN_CLIPS_PER_HOUR,
                    SleepSoundMonitorConfig.MAX_CLIPS_PER_HOUR
                )
                prefs[Keys.MAX_MERGED_CLIP_SECONDS] = updated.maxMergedClipSeconds.coerceIn(
                    SleepSoundMonitorConfig.MIN_MERGED_CLIP_SECONDS,
                    SleepSoundMonitorConfig.MAX_MERGED_CLIP_SECONDS
                )
                prefs[Keys.MIN_CONFIDENCE] = updated.minConfidence.coerceIn(0.10f, 0.80f)
                prefs[Keys.RETENTION_POLICY] = updated.retentionPolicy.id
                prefs[Keys.MAX_STORAGE_MB] = updated.maxStorageMb.coerceIn(
                    SleepSoundMonitorConfig.MIN_MAX_STORAGE_MB,
                    SleepSoundMonitorConfig.MAX_MAX_STORAGE_MB
                )
                prefs[Keys.DELETE_UNMARKED_AFTER_WAKE] = updated.deleteUnmarkedAfterWake
                prefs[Keys.PENDING_WAKE_NIGHT_ENDED_AT] =
                    if (updated.deleteUnmarkedAfterWake) updated.pendingWakeCleanupNightEndedAtMillis else 0L
                prefs[Keys.PENDING_WAKE_DEADLINE] =
                    if (updated.deleteUnmarkedAfterWake) updated.pendingWakeCleanupDeadlineMillis else 0L
            }
        }

    fun clipsDirectory(): File {
        return File(context.filesDir, CLIPS_SUBDIR).apply { mkdirs() }
    }

    fun createClipFile(timestampMillis: Long, eventId: String = UUID.randomUUID().toString()): File {
        val shortId = eventId.take(8)
        return File(clipsDirectory(), "clip_${timestampMillis}_$shortId.wav")
    }

    suspend fun saveEvent(event: SleepSoundEvent) = withContext(ioDispatcher) {
        val resolvedSize = if (event.fileSizeBytes > 0L) {
            event.fileSizeBytes
        } else {
            resolveFileSizeBytes(event.audioFilePath)
        }
        dao.upsert(SleepSoundEventEntity.fromDomain(event.copy(fileSizeBytes = resolvedSize)))
    }

    suspend fun getAllEvents(): List<SleepSoundEvent> = withContext(ioDispatcher) {
        dao.getAll().map { it.toDomain() }
    }

    suspend fun getTimelinePage(
        selectedCategory: SleepSoundCategory?,
        starredOnly: Boolean,
        limit: Int = DEFAULT_PAGE_SIZE,
        offset: Int = 0
    ): List<SleepSoundEvent> = withContext(ioDispatcher) {
        dao.getEventsPage(
            categoryId = selectedCategory?.id,
            starredOnly = starredOnly,
            limit = limit.coerceIn(1, MAX_PAGE_SIZE),
            offset = offset.coerceAtLeast(0)
        ).map { it.toDomain() }
    }

    suspend fun toggleStar(eventId: String, starred: Boolean) = withContext(ioDispatcher) {
        dao.setStarred(eventId, starred)
    }

    suspend fun deleteEvent(eventId: String) = withContext(ioDispatcher) {
        val entity = dao.getById(eventId)
        dao.deleteById(eventId)
        if (entity != null && entity.audioFilePath.isNotBlank()) {
            runCatching { File(entity.audioFilePath).delete() }
        }
    }

    suspend fun deleteAllEvents(): Int = withContext(ioDispatcher) {
        val paths = dao.getAllFilePaths()
        val count = dao.getTotalCount()
        dao.deleteAll()
        paths.forEach { path ->
            runCatching { File(path).delete() }
        }
        val dir = File(context.filesDir, CLIPS_SUBDIR)
        if (dir.exists()) {
            dir.listFiles()?.forEach { file ->
                runCatching { if (file.isFile) file.delete() }
            }
        }
        clearWakeupReviewWindow()
        count
    }

    suspend fun getEventsCountSince(sinceMillis: Long): Int = withContext(ioDispatcher) {
        dao.getCountSince(sinceMillis)
    }

    suspend fun analyzeNoiseAndDuplicateCandidates(
        duplicateGapMillis: Long = com.example.domain.model.SleepSoundDuplicateNoisePlanner.DEFAULT_DUPLICATE_GAP_MS
    ): com.example.domain.model.DuplicateNoiseCleanupSummary = withContext(ioDispatcher) {
        val allEvents = dao.getAll().map { it.toDomain() }
        com.example.domain.model.SleepSoundDuplicateNoisePlanner.analyze(
            events = allEvents,
            duplicateGapMillis = duplicateGapMillis
        )
    }

    suspend fun deleteNoiseAndDuplicateCandidates(
        duplicateGapMillis: Long = com.example.domain.model.SleepSoundDuplicateNoisePlanner.DEFAULT_DUPLICATE_GAP_MS
    ): Int = withContext(ioDispatcher) {
        val summary = analyzeNoiseAndDuplicateCandidates(duplicateGapMillis)
        if (summary.candidateIds.isEmpty()) return@withContext 0
        val filePaths = ArrayList<String>(summary.candidateIds.size)
        summary.candidateIds.chunked(DELETE_BATCH_SIZE).forEach { batch ->
            dao.getByIds(batch).forEach { entity ->
                if (!entity.starred && entity.audioFilePath.isNotBlank()) {
                    filePaths.add(entity.audioFilePath)
                }
            }
            dao.deleteByIds(batch)
        }
        filePaths.forEach { path ->
            runCatching { File(path).delete() }
        }
        summary.candidateIds.size
    }

    /**
     * Populates stored `fileSizeBytes` lazily in bounded batches for legacy rows created
     * before Room migration v8→v9. Runs strictly on [ioDispatcher].
     */
    suspend fun backfillMissingFileSizesIfNeeded(batchSize: Int = 250): Int = withContext(ioDispatcher) {
        val missing = dao.getEventsMissingFileSize(batchSize.coerceIn(1, 1000))
        if (missing.isEmpty()) return@withContext 0
        var updated = 0
        missing.forEach { entity ->
            val size = resolveFileSizeBytes(entity.audioFilePath)
            if (size > 0L) {
                dao.updateFileSize(entity.id, size)
                updated++
            }
        }
        updated
    }

    suspend fun computeUsedStorageBytes(): Long = withContext(ioDispatcher) {
        // Use SQL aggregate directly — avoids scanning thousands of files on disk when opening UI
        dao.getTotalStoredBytes().coerceAtLeast(0L)
    }

    suspend fun markWakeupReviewWindowIfNeeded(nightEndedAtMillis: Long = System.currentTimeMillis()) =
        withContext(ioDispatcher) {
            val cfg = getConfig()
            if (!cfg.deleteUnmarkedAfterWake) return@withContext
            val hasUnstarred = dao.hasUnstarredUpTo(nightEndedAtMillis)
            if (!hasUnstarred) return@withContext
            updateConfig { current ->
                current.copy(
                    pendingWakeCleanupNightEndedAtMillis = nightEndedAtMillis,
                    pendingWakeCleanupDeadlineMillis = nightEndedAtMillis + SleepSoundMonitorConfig.WAKE_CLEANUP_WINDOW_MILLIS
                )
            }
        }

    suspend fun clearWakeupReviewWindow() {
        updateConfig { current ->
            current.copy(
                pendingWakeCleanupNightEndedAtMillis = 0L,
                pendingWakeCleanupDeadlineMillis = 0L
            )
        }
    }

    suspend fun getPendingWakeupReviewEvents(
        nowMillis: Long = System.currentTimeMillis(),
        limit: Int = 5
    ): List<SleepSoundEvent> = withContext(ioDispatcher) {
        val cfg = getConfig()
        if (!cfg.deleteUnmarkedAfterWake || cfg.pendingWakeCleanupDeadlineMillis <= nowMillis) {
            return@withContext emptyList()
        }
        val nightEndedAt = cfg.pendingWakeCleanupNightEndedAtMillis
        dao.getPendingWakeupPreview(
            nightEndedAtMillis = nightEndedAt,
            limit = limit.coerceIn(1, 50)
        ).map { it.toDomain() }
    }

    suspend fun runAutoCleanup(nowMillis: Long = System.currentTimeMillis()): SleepSoundCleanupPlan =
        withContext(ioDispatcher) {
            val cfg = getConfig()
            val retentionDays = cfg.retentionPolicy.days
            val wakeDeadlineExpired = cfg.deleteUnmarkedAfterWake &&
                cfg.pendingWakeCleanupDeadlineMillis in 1L..nowMillis
            val wakeNeedsClear = !cfg.deleteUnmarkedAfterWake &&
                cfg.pendingWakeCleanupDeadlineMillis > 0L

            val maxBytes = cfg.maxStorageMb
                .coerceIn(SleepSoundMonitorConfig.MIN_MAX_STORAGE_MB, SleepSoundMonitorConfig.MAX_MAX_STORAGE_MB)
                .toLong() * 1024L * 1024L
            val totalStoredBytes = dao.getTotalStoredBytes()
            val hasExpiredByAge = if (retentionDays != null) {
                val cutoffMillis = nowMillis - (retentionDays.toLong() * 86_400_000L)
                dao.hasExpiredUnstarred(cutoffMillis)
            } else {
                false
            }

            // Fast path: nothing to expire, wake window not expired, and stored bytes within limit
            if (!hasExpiredByAge && !wakeDeadlineExpired && !wakeNeedsClear && totalStoredBytes <= maxBytes) {
                return@withContext SleepSoundCleanupPlan(remainingBytes = totalStoredBytes.coerceAtLeast(0L))
            }

            val entities = dao.getAll()
            val events = entities.map { it.toDomain() }
            val plan = SleepSoundCleanupPlanner.plan(
                events = events,
                config = cfg,
                nowMillis = nowMillis,
                fileSizeProvider = { event ->
                    if (event.fileSizeBytes > 0L) {
                        event.fileSizeBytes
                    } else {
                        resolveFileSizeBytes(event.audioFilePath)
                    }
                }
            )

            if (plan.eventsToDelete.isNotEmpty()) {
                plan.eventsToDelete
                    .map { it.id }
                    .chunked(DELETE_BATCH_SIZE)
                    .forEach { batch ->
                        dao.deleteByIds(batch)
                    }
                plan.eventsToDelete.forEach { event ->
                    if (event.audioFilePath.isNotBlank()) {
                        runCatching { File(event.audioFilePath).delete() }
                    }
                }
            }

            if (plan.shouldClearWakeWindow) {
                clearWakeupReviewWindow()
            }

            plan
        }

    suspend fun importEventsIfMissing(events: List<SleepSoundEvent>): Int = withContext(ioDispatcher) {
        if (events.isEmpty()) return@withContext 0
        val existingIds = dao.getAllIds().toSet()
        val missing = events.filter { it.id !in existingIds }
        if (missing.isEmpty()) return@withContext 0
        val entities = missing.map { event ->
            val size = if (event.fileSizeBytes > 0L) event.fileSizeBytes else resolveFileSizeBytes(event.audioFilePath)
            SleepSoundEventEntity.fromDomain(event.copy(fileSizeBytes = size))
        }
        entities.chunked(UPSERT_BATCH_SIZE).forEach { batch ->
            dao.upsertAll(batch)
        }
        missing.size
    }

    private fun resolveFileSizeBytes(path: String): Long {
        if (path.isBlank()) return 0L
        return runCatching {
            val file = File(path)
            if (file.exists() && file.isFile) file.length().coerceAtLeast(0L) else 0L
        }.getOrDefault(0L)
    }

    companion object {
        const val CLIPS_SUBDIR = "sleep_sound_clips"
        const val DEFAULT_PAGE_SIZE = 20
        private const val MAX_PAGE_SIZE = 100
        private const val DELETE_BATCH_SIZE = 400
        private const val UPSERT_BATCH_SIZE = 250
    }
}
