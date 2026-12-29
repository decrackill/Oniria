package com.example.domain.model

import com.example.ui.util.dayKeyFromMillis
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID
import kotlin.random.Random

data class RealityCheckConfig(
    val enabled: Boolean = false,
    val dailyCount: Int = DEFAULT_DAILY_COUNT,
    val startHour: Int = DEFAULT_START_HOUR,
    val startMinute: Int = DEFAULT_START_MINUTE,
    val endHour: Int = DEFAULT_END_HOUR,
    val endMinute: Int = DEFAULT_END_MINUTE,
    val sleepModeEnabled: Boolean = false
) {
    val startMinuteOfDay: Int
        get() = (startHour.coerceIn(0, 23) * 60) + startMinute.coerceIn(0, 59)

    val endMinuteOfDay: Int
        get() = (endHour.coerceIn(0, 23) * 60) + endMinute.coerceIn(0, 59)

    companion object {
        const val MIN_DAILY_COUNT = 3
        const val MAX_DAILY_COUNT = 10
        const val DEFAULT_DAILY_COUNT = 6
        const val MIN_SPACING_MINUTES = 60
        const val DEFAULT_START_HOUR = 9
        const val DEFAULT_START_MINUTE = 0
        const val DEFAULT_END_HOUR = 21
        const val DEFAULT_END_MINUTE = 0
    }
}

data class RealityCheckChallenge(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val isDefault: Boolean = false
)

enum class RealityCheckAwareness(val labelEs: String) {
    ATTENTIVE("Atento"),
    AUTOPILOT("Piloto automático")
}

data class RealityCheckLog(
    val id: String = UUID.randomUUID().toString(),
    val challengeId: String,
    val challengeText: String,
    val scheduledAtMillis: Long,
    val respondedAtMillis: Long,
    val awareness: RealityCheckAwareness,
    val completed: Boolean = true
)

data class RealityCheckDayCount(
    val dayEpoch: Long,
    val label: String,
    val completedCount: Int,
    val attentiveCount: Int
)

data class RealityCheckStats(
    val totalCompleted: Int = 0,
    val todayCompleted: Int = 0,
    val currentStreakDays: Int = 0,
    val attentivePercent: Int = 0,
    val dailyHistory: List<RealityCheckDayCount> = emptyList()
)

data class PracticedRealityChallengeSuggestion(
    val challengeId: String,
    val challengeText: String,
    val practiceCount: Int,
    val attentivePercent: Int
)

data class PendingRealityCheckPrompt(
    val challengeId: String,
    val challengeText: String,
    val scheduledAtMillis: Long
)

data class LucidMorningRecord(
    val id: String = UUID.randomUUID().toString(),
    val nightStartMillis: Long,
    val recordedAtMillis: Long,
    val wakeupCount: Int = 0,
    val recallNotes: String = "",
    val summary: String = "Registro de la mañana"
)

object RealityCheckDefaults {

    val DEFAULT_CHALLENGES: List<RealityCheckChallenge> = listOf(
        RealityCheckChallenge(
            id = "rc_default_1",
            text = "¿Estoy soñando? Tápate la nariz e intenta respirar.",
            isDefault = true
        ),
        RealityCheckChallenge(
            id = "rc_default_2",
            text = "Mírate las manos. ¿Cuántos dedos ves? Cuéntalos dos veces.",
            isDefault = true
        ),
        RealityCheckChallenge(
            id = "rc_default_3",
            text = "Lee un texto, mira a otro lado y vuelve a leerlo. ¿Cambió?",
            isDefault = true
        ),
        RealityCheckChallenge(
            id = "rc_default_4",
            text = "Mira un reloj, aparta la vista y vuelve a mirarlo.",
            isDefault = true
        ),
        RealityCheckChallenge(
            id = "rc_default_5",
            text = "Salta: ¿caes normal o flotas?",
            isDefault = true
        ),
        RealityCheckChallenge(
            id = "rc_default_6",
            text = "¿Cómo llegué aquí? Recuerda los últimos 5 minutos.",
            isDefault = true
        ),
        RealityCheckChallenge(
            id = "rc_default_7",
            text = "Observa a tu alrededor: ¿algo está raro o fuera de lugar?",
            isDefault = true
        ),
        RealityCheckChallenge(
            id = "rc_default_8",
            text = "Detente 10 segundos: respira y nota qué ves, oyes y sientes.",
            isDefault = true
        ),
        RealityCheckChallenge(
            id = "rc_default_9",
            text = "Repite: la próxima vez que sueñe, me daré cuenta.",
            isDefault = true
        )
    )
}

object RealityCheckPlanner {

    private const val ONE_MINUTE_MS = 60_000L

    /**
     * Generates distinct randomized timestamps within [config.startMinuteOfDay .. config.endMinuteOfDay]
     * on the calendar day containing [dayReferenceMillis], enforcing at least [minSpacingMinutes] (default 60)
     * between consecutive reminders.
     */
    fun generateDailySchedule(
        dayReferenceMillis: Long,
        config: RealityCheckConfig,
        minSpacingMinutes: Int = RealityCheckConfig.MIN_SPACING_MINUTES,
        random: Random = Random.Default
    ): List<Long> {
        val requestedCount = config.dailyCount.coerceIn(
            RealityCheckConfig.MIN_DAILY_COUNT,
            RealityCheckConfig.MAX_DAILY_COUNT
        )
        val startMin = config.startMinuteOfDay.coerceIn(0, 23 * 60 + 58)
        val endMin = config.endMinuteOfDay.coerceIn(startMin + 1, 23 * 60 + 59)
        val windowMinutes = endMin - startMin
        val safeSpacing = minSpacingMinutes.coerceAtLeast(1)

        val maxPossible = (windowMinutes / safeSpacing) + 1
        val effectiveCount = minOf(requestedCount, maxPossible).coerceAtLeast(1)

        val dayMidnightMillis = Calendar.getInstance().apply {
            timeInMillis = dayReferenceMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val minutesOfDay: List<Int> = if (effectiveCount == 1) {
            listOf(startMin + random.nextInt(windowMinutes + 1))
        } else {
            val slack = (windowMinutes - (effectiveCount - 1) * safeSpacing).coerceAtLeast(0)
            val offsets = List(effectiveCount) {
                if (slack == 0) 0 else random.nextInt(slack + 1)
            }.sorted()
            offsets.mapIndexed { index, extra ->
                (startMin + index * safeSpacing + extra).coerceIn(startMin, endMin)
            }
        }

        return minutesOfDay.map { minuteOfDay ->
            dayMidnightMillis + minuteOfDay * ONE_MINUTE_MS
        }.distinct().sorted()
    }

    fun pickNextChallenge(
        challenges: List<RealityCheckChallenge>,
        lastChallengeId: String?,
        random: Random = Random.Default
    ): RealityCheckChallenge {
        val pool = challenges.filter { it.text.isNotBlank() }.ifEmpty {
            RealityCheckDefaults.DEFAULT_CHALLENGES
        }
        val candidates = if (pool.size > 1 && !lastChallengeId.isNullOrBlank()) {
            pool.filterNot { it.id == lastChallengeId }.ifEmpty { pool }
        } else {
            pool
        }
        return candidates[random.nextInt(candidates.size)]
    }

    fun shouldSuppressReminder(
        lucidNightSession: LucidNightSession,
        config: RealityCheckConfig,
        isDndRestricted: Boolean
    ): Boolean {
        if (!config.enabled) return true
        if (lucidNightSession.isActive) return true
        if (config.sleepModeEnabled) return true
        if (isDndRestricted) return true
        return false
    }

    fun computeNextMidnightMillis(nowMillis: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 5)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun dayIdentifier(millis: Long): String {
        val key = dayKeyFromMillis(millis)
        return String.format(java.util.Locale.ROOT, "%04d-%02d-%02d", key.year, key.month + 1, key.day)
    }

    fun epochDay(millis: Long): Long {
        val key = dayKeyFromMillis(millis)
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(key.year, key.month, key.day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis / 86_400_000L
    }

    fun calculateStats(
        logs: List<RealityCheckLog>,
        nowMillis: Long = System.currentTimeMillis()
    ): RealityCheckStats {
        val completedLogs = logs.filter { it.completed }
        if (completedLogs.isEmpty()) return RealityCheckStats()

        val todayEpoch = epochDay(nowMillis)
        val byDay = completedLogs.groupBy { epochDay(it.respondedAtMillis) }
        val todayCompleted = byDay[todayEpoch]?.size ?: 0

        val attentiveTotal = completedLogs.count { it.awareness == RealityCheckAwareness.ATTENTIVE }
        val attentivePercent = ((attentiveTotal * 100.0) / completedLogs.size).toInt().coerceIn(0, 100)

        val anchorDay = when {
            todayEpoch in byDay -> todayEpoch
            (todayEpoch - 1L) in byDay -> todayEpoch - 1L
            else -> null
        }
        var currentStreak = 0
        if (anchorDay != null) {
            var cursor = anchorDay
            while (cursor in byDay) {
                currentStreak++
                cursor--
            }
        }

        val dailyHistory = byDay.entries
            .sortedByDescending { it.key }
            .take(14)
            .map { (dayEpochVal, dayLogs) ->
                val sampleMillis = dayLogs.first().respondedAtMillis
                val key = dayKeyFromMillis(sampleMillis)
                val label = String.format(java.util.Locale.ROOT, "%02d/%02d", key.day, key.month + 1)
                RealityCheckDayCount(
                    dayEpoch = dayEpochVal,
                    label = label,
                    completedCount = dayLogs.size,
                    attentiveCount = dayLogs.count { it.awareness == RealityCheckAwareness.ATTENTIVE }
                )
            }

        return RealityCheckStats(
            totalCompleted = completedLogs.size,
            todayCompleted = todayCompleted,
            currentStreakDays = currentStreak,
            attentivePercent = attentivePercent,
            dailyHistory = dailyHistory
        )
    }

    fun suggestPracticedChallengeForDream(
        logs: List<RealityCheckLog>,
        referenceMillis: Long,
        lookbackDays: Int = 7
    ): PracticedRealityChallengeSuggestion? {
        val completed = logs.filter { it.completed && it.challengeText.isNotBlank() }
        if (completed.isEmpty()) return null

        val lookbackMs = lookbackDays.coerceAtLeast(1) * 86_400_000L
        val forwardGraceMs = 86_400_000L
        val windowLogs = completed.filter {
            it.respondedAtMillis in (referenceMillis - lookbackMs)..(referenceMillis + forwardGraceMs)
        }
        val targetLogs = windowLogs.ifEmpty {
            val extendedLookbackMs = 30L * 86_400_000L
            completed.filter {
                it.respondedAtMillis in (referenceMillis - extendedLookbackMs)..(referenceMillis + forwardGraceMs)
            }
        }
        if (targetLogs.isEmpty()) return null

        val grouped = targetLogs.groupBy { it.challengeId.ifBlank { it.challengeText } }
        val topGroup = grouped.values.maxWithOrNull(
            compareBy<List<RealityCheckLog>> { it.size }
                .thenBy { group -> group.maxOf { it.respondedAtMillis } }
        ) ?: return null

        val latest = topGroup.maxBy { it.respondedAtMillis }
        val attentive = topGroup.count { it.awareness == RealityCheckAwareness.ATTENTIVE }
        val pct = ((attentive * 100.0) / topGroup.size).toInt().coerceIn(0, 100)

        return PracticedRealityChallengeSuggestion(
            challengeId = latest.challengeId,
            challengeText = latest.challengeText,
            practiceCount = topGroup.size,
            attentivePercent = pct
        )
    }
}
