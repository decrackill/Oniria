package com.example.domain.model

import java.util.Calendar

data class LucidNightConfig(
    val sleepLatencyMinutes: Int = DEFAULT_SLEEP_LATENCY_MINUTES,
    val firstDelayMinutes: Int = DEFAULT_FIRST_DELAY_MINUTES,
    val maxWakeups: Int = DEFAULT_MAX_WAKEUPS,
    val cycleIntervalMinutes: Int = CYCLE_INTERVAL_MINUTES,
    val snoozeMinutes: Int = DEFAULT_SNOOZE_MINUTES,
    val finalWakeHour: Int = DEFAULT_FINAL_WAKE_HOUR,
    val finalWakeMinute: Int = DEFAULT_FINAL_WAKE_MINUTE
) {
    companion object {
        const val DEFAULT_SLEEP_LATENCY_MINUTES = 15
        const val DEFAULT_FIRST_DELAY_MINUTES = 300 // 5 hours
        const val DEFAULT_MAX_WAKEUPS = 3
        const val CYCLE_INTERVAL_MINUTES = 90
        const val DEFAULT_SNOOZE_MINUTES = 10
        const val DEFAULT_FINAL_WAKE_HOUR = 7
        const val DEFAULT_FINAL_WAKE_MINUTE = 30
        const val MILD_AFFIRMATION =
            "La próxima vez que sueñe, me daré cuenta de que estoy soñando"
    }
}

data class PlannedLucidAlarm(
    val wakeupIndex: Int,
    val triggerAtMillis: Long,
    val isFinalDeadline: Boolean,
    val label: String
)

data class LucidNightPlan(
    val bedTimeMillis: Long,
    val sleepOnsetMillis: Long,
    val finalDeadlineMillis: Long,
    val alarms: List<PlannedLucidAlarm>
)

data class LucidNightSession(
    val isActive: Boolean = false,
    val bedTimeMillis: Long = 0L,
    val currentWakeupIndex: Int = 1,
    val maxWakeups: Int = LucidNightConfig.DEFAULT_MAX_WAKEUPS,
    val sleepLatencyMinutes: Int = LucidNightConfig.DEFAULT_SLEEP_LATENCY_MINUTES,
    val firstDelayMinutes: Int = LucidNightConfig.DEFAULT_FIRST_DELAY_MINUTES,
    val cycleIntervalMinutes: Int = LucidNightConfig.CYCLE_INTERVAL_MINUTES,
    val snoozeMinutes: Int = LucidNightConfig.DEFAULT_SNOOZE_MINUTES,
    val finalDeadlineMillis: Long = 0L,
    val nextAlarmAtMillis: Long = 0L,
    val isSnoozed: Boolean = false,
    val isFinalAlarm: Boolean = false,
    val hasAlarmRung: Boolean = false
)

object LucidNightPlanner {

    private const val ONE_MINUTE_MS = 60_000L

    fun alarmLabel(
        wakeupIndex: Int,
        isFinalAlarm: Boolean,
        hasPrecedingThirdAlarm: Boolean = false
    ): String {
        if (isFinalAlarm) {
            return if (hasPrecedingThirdAlarm) "Alarma final (límite)" else "Alarma final"
        }
        return when (wakeupIndex) {
            1 -> "Primera alarma"
            2 -> "Segunda alarma"
            else -> "Alarma final"
        }
    }

    fun computeFinalDeadlineMillis(
        referenceNowMillis: Long,
        finalWakeHour: Int,
        finalWakeMinute: Int
    ): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = referenceNowMillis
            set(Calendar.HOUR_OF_DAY, finalWakeHour.coerceIn(0, 23))
            set(Calendar.MINUTE, finalWakeMinute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= referenceNowMillis) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    fun buildPreviewPlan(
        nowMillis: Long,
        config: LucidNightConfig
    ): LucidNightPlan {
        val safeLatency = config.sleepLatencyMinutes.coerceAtLeast(0)
        val safeFirstDelay = config.firstDelayMinutes.coerceAtLeast(15)
        val safeWakeups = config.maxWakeups.coerceIn(1, 3)
        val safeCycle = config.cycleIntervalMinutes.coerceAtLeast(15)

        val sleepOnset = nowMillis + safeLatency * ONE_MINUTE_MS
        val finalDeadline = computeFinalDeadlineMillis(
            referenceNowMillis = nowMillis,
            finalWakeHour = config.finalWakeHour,
            finalWakeMinute = config.finalWakeMinute
        )

        val alarms = mutableListOf<PlannedLucidAlarm>()
        val rawFirst = sleepOnset + safeFirstDelay * ONE_MINUTE_MS
        val clampedFirst = minOf(rawFirst, finalDeadline)
        val firstIsFinal = clampedFirst >= finalDeadline

        alarms.add(
            PlannedLucidAlarm(
                wakeupIndex = 1,
                triggerAtMillis = clampedFirst,
                isFinalDeadline = firstIsFinal,
                label = alarmLabel(wakeupIndex = 1, isFinalAlarm = firstIsFinal)
            )
        )

        var previous = clampedFirst
        for (index in 2..safeWakeups) {
            if (previous >= finalDeadline) break
            val nextCandidate = previous + safeCycle * ONE_MINUTE_MS
            val clampedNext = minOf(nextCandidate, finalDeadline)
            val hitsDeadline = clampedNext >= finalDeadline
            alarms.add(
                PlannedLucidAlarm(
                    wakeupIndex = index,
                    triggerAtMillis = clampedNext,
                    isFinalDeadline = hitsDeadline,
                    label = alarmLabel(wakeupIndex = index, isFinalAlarm = hitsDeadline)
                )
            )
            previous = clampedNext
        }

        if (previous < finalDeadline) {
            val hasThirdWakeup = alarms.size >= 3
            alarms.add(
                PlannedLucidAlarm(
                    wakeupIndex = alarms.size + 1,
                    triggerAtMillis = finalDeadline,
                    isFinalDeadline = true,
                    label = alarmLabel(
                        wakeupIndex = alarms.size + 1,
                        isFinalAlarm = true,
                        hasPrecedingThirdAlarm = hasThirdWakeup
                    )
                )
            )
        }

        return LucidNightPlan(
            bedTimeMillis = nowMillis,
            sleepOnsetMillis = sleepOnset,
            finalDeadlineMillis = finalDeadline,
            alarms = alarms
        )
    }

    fun startSession(
        nowMillis: Long,
        config: LucidNightConfig
    ): LucidNightSession {
        val plan = buildPreviewPlan(nowMillis, config)
        val firstAlarm = plan.alarms.first()
        return LucidNightSession(
            isActive = true,
            bedTimeMillis = nowMillis,
            currentWakeupIndex = 1,
            maxWakeups = config.maxWakeups.coerceIn(1, 3),
            sleepLatencyMinutes = config.sleepLatencyMinutes.coerceAtLeast(0),
            firstDelayMinutes = config.firstDelayMinutes.coerceAtLeast(15),
            cycleIntervalMinutes = config.cycleIntervalMinutes.coerceAtLeast(15),
            snoozeMinutes = config.snoozeMinutes.coerceAtLeast(1),
            finalDeadlineMillis = plan.finalDeadlineMillis,
            nextAlarmAtMillis = firstAlarm.triggerAtMillis,
            isSnoozed = false,
            isFinalAlarm = firstAlarm.isFinalDeadline,
            hasAlarmRung = false
        )
    }

    /**
     * Schedules the next alarm after user taps "Volver a dormir":
     * adds sleep latency again + 90-minute cycle, capped by finalDeadlineMillis.
     * Returns null if there are no remaining alarms before/at the final deadline.
     */
    fun scheduleBackToSleep(
        session: LucidNightSession,
        nowMillis: Long
    ): LucidNightSession? {
        if (!session.isActive || session.isFinalAlarm) return null
        if (nowMillis >= session.finalDeadlineMillis) return null

        val nextIndex = session.currentWakeupIndex + 1
        if (nextIndex > session.maxWakeups) {
            // All optional MILD wakeups done; schedule final wake-up at final deadline if still in the future
            return session.copy(
                currentWakeupIndex = nextIndex,
                nextAlarmAtMillis = session.finalDeadlineMillis,
                isSnoozed = false,
                isFinalAlarm = true,
                hasAlarmRung = false
            )
        }

        val candidateMillis = nowMillis +
            (session.sleepLatencyMinutes + session.cycleIntervalMinutes) * ONE_MINUTE_MS
        val nextTrigger = minOf(candidateMillis, session.finalDeadlineMillis)
        val hitsDeadline = nextTrigger >= session.finalDeadlineMillis

        return session.copy(
            currentWakeupIndex = nextIndex,
            nextAlarmAtMillis = nextTrigger,
            isSnoozed = false,
            isFinalAlarm = hitsDeadline,
            hasAlarmRung = false
        )
    }

    fun scheduleSnooze(
        session: LucidNightSession,
        nowMillis: Long
    ): LucidNightSession? {
        if (!session.isActive) return null
        val candidate = nowMillis + session.snoozeMinutes.coerceAtLeast(1) * ONE_MINUTE_MS
        val target = if (session.finalDeadlineMillis > nowMillis) {
            minOf(candidate, session.finalDeadlineMillis)
        } else {
            candidate
        }
        return session.copy(
            nextAlarmAtMillis = target,
            isSnoozed = true,
            isFinalAlarm = session.isFinalAlarm || target >= session.finalDeadlineMillis
        )
    }
}
