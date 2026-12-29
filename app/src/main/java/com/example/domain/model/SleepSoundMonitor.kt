package com.example.domain.model

import java.util.Calendar
import java.util.UUID

enum class SleepMonitorSensitivity(
    val id: String,
    val label: String,
    val description: String,
    val marginDb: Double,
    val minTriggerDb: Double
) {
    LOW(
        id = "low",
        label = "Baja",
        description = "Solo sonidos fuertes (+16 dB sobre el ambiente)",
        marginDb = 16.0,
        minTriggerDb = -40.0
    ),
    MEDIUM(
        id = "medium",
        label = "Media",
        description = "Equilibrada (+11 dB sobre el ruido de fondo)",
        marginDb = 11.0,
        minTriggerDb = -46.0
    ),
    HIGH(
        id = "high",
        label = "Alta",
        description = "Capta sonidos suaves (+7 dB sobre el ambiente)",
        marginDb = 7.0,
        minTriggerDb = -52.0
    );

    companion object {
        fun fromId(id: String?): SleepMonitorSensitivity =
            entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

enum class SleepSoundRetentionPolicy(
    val id: String,
    val label: String,
    val days: Int?
) {
    DAYS_1("1_day", "1 día", 1),
    DAYS_3("3_days", "3 días", 3),
    DAYS_7("7_days", "7 días", 7),
    DAYS_30("30_days", "30 días", 30),
    MANUAL("manual", "Hasta que yo los borre", null);

    companion object {
        fun fromId(id: String?): SleepSoundRetentionPolicy =
            entries.firstOrNull { it.id == id } ?: DAYS_7
    }
}

data class SleepSoundMonitorConfig(
    val enabled: Boolean = false,
    val startDelayMinutes: Int = DEFAULT_START_DELAY_MINUTES,
    val standaloneStartDelayMinutes: Int = DEFAULT_STANDALONE_START_DELAY_MINUTES,
    val endTimeEnabled: Boolean = false,
    val endHour: Int = DEFAULT_END_HOUR,
    val endMinute: Int = DEFAULT_END_MINUTE,
    val autoStartWithLucidNight: Boolean = false,
    val sensitivity: SleepMonitorSensitivity = SleepMonitorSensitivity.MEDIUM,
    val clipDurationSeconds: Int = DEFAULT_CLIP_DURATION_SECONDS,
    val minPauseBetweenClipsSeconds: Int = DEFAULT_MIN_PAUSE_SECONDS,
    val maxClipsPerHour: Int = DEFAULT_MAX_CLIPS_PER_HOUR,
    val maxMergedClipSeconds: Int = DEFAULT_MAX_MERGED_CLIP_SECONDS,
    val minConfidence: Float = DEFAULT_MIN_CONFIDENCE,
    val retentionPolicy: SleepSoundRetentionPolicy = SleepSoundRetentionPolicy.DAYS_7,
    val maxStorageMb: Int = DEFAULT_MAX_STORAGE_MB,
    val deleteUnmarkedAfterWake: Boolean = false,
    val pendingWakeCleanupNightEndedAtMillis: Long = 0L,
    val pendingWakeCleanupDeadlineMillis: Long = 0L
) {
    /**
     * Computes the next wall-clock timestamp for [endHour]:[endMinute] strictly after [nowMillis].
     * Returns 0L when [endTimeEnabled] is false.
     */
    fun computeNextEndTimeMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        if (!endTimeEnabled) return 0L
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, endHour.coerceIn(0, 23))
            set(Calendar.MINUTE, endMinute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMillis + 30_000L) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return cal.timeInMillis
    }

    companion object {
        const val DEFAULT_START_DELAY_MINUTES = 20
        const val MIN_START_DELAY_MINUTES = 0
        const val MAX_START_DELAY_MINUTES = 120
        const val DEFAULT_STANDALONE_START_DELAY_MINUTES = 0
        const val MIN_STANDALONE_DELAY_MINUTES = 0
        const val MAX_STANDALONE_DELAY_MINUTES = 60
        const val DEFAULT_END_HOUR = 7
        const val DEFAULT_END_MINUTE = 0
        const val DEFAULT_CLIP_DURATION_SECONDS = 15
        const val MIN_CLIP_DURATION_SECONDS = 10
        const val MAX_CLIP_DURATION_SECONDS = 30
        const val DEFAULT_MIN_PAUSE_SECONDS = 20
        const val MIN_PAUSE_SECONDS = 5
        const val MAX_PAUSE_SECONDS = 180
        const val DEFAULT_MAX_CLIPS_PER_HOUR = 12
        const val MIN_CLIPS_PER_HOUR = 2
        const val MAX_CLIPS_PER_HOUR = 60
        const val DEFAULT_MAX_MERGED_CLIP_SECONDS = 60
        const val MIN_MERGED_CLIP_SECONDS = 20
        const val MAX_MERGED_CLIP_SECONDS = 120
        const val DEFAULT_MIN_EVENT_DURATION_MS = 500
        const val EXCESSIVE_EVENTS_PER_NIGHT_THRESHOLD = 40
        const val PRE_ROLL_SECONDS = 3
        const val DEFAULT_MIN_CONFIDENCE = 0.25f
        const val DEFAULT_MAX_STORAGE_MB = 500
        const val MIN_MAX_STORAGE_MB = 100
        const val MAX_MAX_STORAGE_MB = 2000
        const val WAKE_CLEANUP_WINDOW_MILLIS = 24L * 3_600_000L
        val STORAGE_LIMIT_PRESETS_MB = listOf(100, 250, 500, 1000, 2000)
        val STANDALONE_DELAY_PRESETS_MINUTES = listOf(0, 10, 20, 30, 45, 60)
        val MIN_PAUSE_PRESETS_SECONDS = listOf(10, 20, 30, 60)
        val MAX_PER_HOUR_PRESETS = listOf(6, 12, 20, 30)
    }
}

enum class SleepSoundCategory(
    val id: String,
    val displayName: String
) {
    HUMAN_VOICE("human_voice", "Voz humana"),
    SNORE_BREATHING("snore_breathing", "Ronquido o respiración"),
    ANIMAL("animal", "Animal"),
    EXTERNAL_NOISE("external_noise", "Ruido externo"),
    BED_MOVEMENT("bed_movement", "Movimiento en la cama"),
    INDISTINGUISHABLE("indistinguishable", "Ruido indistinguible"),
    UNIDENTIFIED("unidentified", "No identificado");

    companion object {
        fun fromId(id: String?): SleepSoundCategory =
            entries.firstOrNull { it.id == id } ?: UNIDENTIFIED
    }
}

data class SleepSoundEvent(
    val id: String = UUID.randomUUID().toString(),
    val recordedAtMillis: Long,
    val durationSeconds: Int,
    val category: SleepSoundCategory,
    val yamnetLabel: String,
    val confidence: Float,
    val peakDb: Float = -35f,
    val audioFilePath: String,
    val starred: Boolean = false,
    val fileSizeBytes: Long = 0L
)

data class SleepMonitorRuntimeState(
    val isServiceRunning: Boolean = false,
    val isStandaloneSession: Boolean = false,
    val isWaitingDelay: Boolean = false,
    val isCapturingClip: Boolean = false,
    val delayEndsAtMillis: Long = 0L,
    val endAtMillis: Long = 0L,
    val currentDb: Double = -80.0,
    val noiseFloorDb: Double = -60.0,
    val batteryPercent: Int = 100,
    val isCharging: Boolean = true,
    val lowBatteryWarning: Boolean = false,
    val statusText: String = "",
    val clipsCapturedTonight: Int = 0,
    val clipsThisHour: Int = 0,
    val discardedNoiseCount: Int = 0,
    val excessiveEventsWarning: Boolean = false,
    val coordinatorPauseLabel: String = "Escuchando",
    val isPausedByExternalAudio: Boolean = false
)

data class SleepHourBucket(
    val hourOfDay: Int,
    val count: Int
)

data class SleepSoundTimelineSummary(
    val totalCount: Int = 0,
    val starredCount: Int = 0,
    val countsByCategory: Map<SleepSoundCategory, Int> = emptyMap(),
    val countsByHour: List<SleepHourBucket> = emptyList()
)

object SleepSoundSummaryCalculator {

    fun summarize(events: List<SleepSoundEvent>): SleepSoundTimelineSummary {
        if (events.isEmpty()) return SleepSoundTimelineSummary()

        val byCategory = LinkedHashMap<SleepSoundCategory, Int>()
        SleepSoundCategory.entries.forEach { category ->
            val count = events.count { it.category == category }
            if (count > 0) {
                byCategory[category] = count
            }
        }

        val byHour = HashMap<Int, Int>()
        val cal = Calendar.getInstance()
        events.forEach { event ->
            cal.timeInMillis = event.recordedAtMillis
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            byHour[hour] = (byHour[hour] ?: 0) + 1
        }
        val hourBuckets = byHour.entries
            .sortedBy { it.key }
            .map { SleepHourBucket(hourOfDay = it.key, count = it.value) }

        return SleepSoundTimelineSummary(
            totalCount = events.size,
            starredCount = events.count { it.starred },
            countsByCategory = byCategory,
            countsByHour = hourBuckets
        )
    }

    fun filter(
        events: List<SleepSoundEvent>,
        selectedCategory: SleepSoundCategory?,
        starredOnly: Boolean
    ): List<SleepSoundEvent> {
        return events.filter { event ->
            val matchesCategory = selectedCategory == null || event.category == selectedCategory
            val matchesStar = !starredOnly || event.starred
            matchesCategory && matchesStar
        }
    }
}

data class SleepSoundCleanupPlan(
    val eventsToDelete: List<SleepSoundEvent> = emptyList(),
    val deletedByAgeCount: Int = 0,
    val deletedByWakeWindowCount: Int = 0,
    val deletedByStorageLimitCount: Int = 0,
    val remainingBytes: Long = 0L,
    val shouldClearWakeWindow: Boolean = false
)

object SleepSoundCleanupPlanner {
    private const val DAY_MILLIS = 86_400_000L
    private const val BYTES_PER_MB = 1024L * 1024L

    fun plan(
        events: List<SleepSoundEvent>,
        config: SleepSoundMonitorConfig,
        nowMillis: Long,
        fileSizeProvider: (SleepSoundEvent) -> Long
    ): SleepSoundCleanupPlan {
        if (events.isEmpty()) {
            val clearWake = config.pendingWakeCleanupDeadlineMillis in 1L..nowMillis
            return SleepSoundCleanupPlan(shouldClearWakeWindow = clearWake)
        }

        val sizeById = events.associate { it.id to fileSizeProvider(it).coerceAtLeast(0L) }
        val toDeleteIds = LinkedHashSet<String>()

        var deletedByAge = 0
        var deletedByWake = 0
        var deletedByStorage = 0

        // 1. Age retention rule (starred events are never auto-deleted).
        val retentionDays = config.retentionPolicy.days
        if (retentionDays != null) {
            val cutoffMillis = nowMillis - (retentionDays.toLong() * DAY_MILLIS)
            events.forEach { event ->
                if (!event.starred && event.recordedAtMillis < cutoffMillis) {
                    if (toDeleteIds.add(event.id)) {
                        deletedByAge++
                    }
                }
            }
        }

        // 2. 24h wake-up review purge rule (unmarked/non-starred from ended night).
        val wakeDeadline = config.pendingWakeCleanupDeadlineMillis
        val wakeWindowExpired = wakeDeadline in 1L..nowMillis
        if (config.deleteUnmarkedAfterWake && wakeWindowExpired) {
            val nightEndedAt = config.pendingWakeCleanupNightEndedAtMillis
            events.forEach { event ->
                val inEndedNight = nightEndedAt <= 0L || event.recordedAtMillis <= nightEndedAt
                if (!event.starred && inEndedNight && event.id !in toDeleteIds) {
                    if (toDeleteIds.add(event.id)) {
                        deletedByWake++
                    }
                }
            }
        }

        // 3. Storage cap rule (default 500 MB): delete UNIDENTIFIED first, then oldest.
        val maxBytes = config.maxStorageMb
            .coerceIn(SleepSoundMonitorConfig.MIN_MAX_STORAGE_MB, SleepSoundMonitorConfig.MAX_MAX_STORAGE_MB)
            .toLong() * BYTES_PER_MB

        var remainingEvents = events.filter { it.id !in toDeleteIds }
        var totalBytes = remainingEvents.sumOf { sizeById[it.id] ?: 0L }

        if (totalBytes > maxBytes) {
            val candidates = remainingEvents
                .filter { !it.starred }
                .sortedWith(
                    compareBy<SleepSoundEvent>(
                        { if (it.category == SleepSoundCategory.UNIDENTIFIED) 0 else 1 },
                        { it.recordedAtMillis }
                    )
                )
            for (candidate in candidates) {
                if (totalBytes <= maxBytes) break
                if (toDeleteIds.add(candidate.id)) {
                    totalBytes -= (sizeById[candidate.id] ?: 0L)
                    deletedByStorage++
                }
            }
            remainingEvents = events.filter { it.id !in toDeleteIds }
            totalBytes = remainingEvents.sumOf { sizeById[it.id] ?: 0L }
        }

        return SleepSoundCleanupPlan(
            eventsToDelete = events.filter { it.id in toDeleteIds },
            deletedByAgeCount = deletedByAge,
            deletedByWakeWindowCount = deletedByWake,
            deletedByStorageLimitCount = deletedByStorage,
            remainingBytes = totalBytes.coerceAtLeast(0L),
            shouldClearWakeWindow = wakeWindowExpired || !config.deleteUnmarkedAfterWake && wakeDeadline > 0L
        )
    }

    fun formatStorageBytesEs(bytes: Long): String {
        val locale = java.util.Locale.forLanguageTag("es-ES")
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= 1024L * 1024L * 1024L -> {
                String.format(locale, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
            }
            safe >= 1024L * 1024L -> {
                String.format(locale, "%.1f MB", safe / (1024.0 * 1024.0))
            }
            safe >= 1024L -> {
                String.format(locale, "%.0f KB", safe / 1024.0)
            }
            else -> "$safe B"
        }
    }
}

data class DuplicateNoiseCleanupSummary(
    val candidateIds: List<String> = emptyList(),
    val constantNoiseCount: Int = 0,
    val duplicateBurstCount: Int = 0,
    val totalBytesToFree: Long = 0L
) {
    val totalCount: Int get() = candidateIds.size
}

/**
 * Selects old non-starred clips caused by constant background noise or rapid consecutive duplicates
 * (e.g., from legacy captures before adaptive rolling floor + minimum pause were added).
 * Starred events are strictly preserved and never returned as deletion candidates.
 */
object SleepSoundDuplicateNoisePlanner {
    const val DEFAULT_DUPLICATE_GAP_MS = 30_000L

    private val CONSTANT_NOISE_LABEL_NEEDLES = listOf(
        "silence", "sin señal", "white noise", "pink noise", "static",
        "mains hum", "hum", "hiss", "buzz", "rumble", "fan",
        "air conditioning", "refrigerator", "vacuum", "inside, small room"
    )

    fun isConstantNoiseEvent(event: SleepSoundEvent): Boolean {
        if (event.category == SleepSoundCategory.INDISTINGUISHABLE) return true
        if (event.category == SleepSoundCategory.UNIDENTIFIED && event.confidence < 0.2f) return true
        val lower = event.yamnetLabel.lowercase(java.util.Locale.ROOT)
        return CONSTANT_NOISE_LABEL_NEEDLES.any { lower.contains(it) }
    }

    fun analyze(
        events: List<SleepSoundEvent>,
        duplicateGapMillis: Long = DEFAULT_DUPLICATE_GAP_MS
    ): DuplicateNoiseCleanupSummary {
        if (events.isEmpty()) return DuplicateNoiseCleanupSummary()

        val sorted = events.sortedBy { it.recordedAtMillis }
        val toDelete = LinkedHashSet<String>()
        var constantNoiseCount = 0
        var duplicateCount = 0
        var bytesToFree = 0L
        var lastKeptAtMillis = Long.MIN_VALUE

        for (event in sorted) {
            if (event.starred) {
                lastKeptAtMillis = event.recordedAtMillis
                continue
            }
            if (isConstantNoiseEvent(event)) {
                if (toDelete.add(event.id)) {
                    constantNoiseCount++
                    bytesToFree += event.fileSizeBytes.coerceAtLeast(0L)
                }
                continue
            }
            if (lastKeptAtMillis != Long.MIN_VALUE &&
                (event.recordedAtMillis - lastKeptAtMillis) in 0L..duplicateGapMillis
            ) {
                if (toDelete.add(event.id)) {
                    duplicateCount++
                    bytesToFree += event.fileSizeBytes.coerceAtLeast(0L)
                }
            } else {
                lastKeptAtMillis = event.recordedAtMillis
            }
        }

        return DuplicateNoiseCleanupSummary(
            candidateIds = toDelete.toList(),
            constantNoiseCount = constantNoiseCount,
            duplicateBurstCount = duplicateCount,
            totalBytesToFree = bytesToFree
        )
    }
}


