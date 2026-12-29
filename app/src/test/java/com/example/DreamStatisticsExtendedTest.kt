package com.example

import com.example.domain.model.AmbientSoundscape
import com.example.domain.model.Dream
import com.example.domain.model.DreamEmotion
import com.example.domain.model.DreamStatisticsExtendedCalculator
import com.example.domain.model.DreamType
import com.example.domain.model.EmotionRangePreset
import com.example.domain.model.LucidMorningRecord
import com.example.domain.model.LucidNightConfig
import com.example.domain.model.MeditationMode
import com.example.domain.model.MeditationSessionRecord
import com.example.domain.model.RealityCheckAwareness
import com.example.domain.model.RealityCheckLog
import com.example.domain.model.SleepSoundCategory
import com.example.domain.model.SleepSoundEvent
import com.example.domain.model.SpanishStatsFormat
import com.example.ui.util.DayKey
import com.example.ui.util.millisForDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DreamStatisticsExtendedTest {

    @Before
    fun resetCache() {
        DreamStatisticsExtendedCalculator.clearCache()
    }

    private fun makeDream(
        id: String,
        day: DayKey,
        hour: Int = 7,
        type: DreamType = DreamType.NORMAL,
        emotions: List<DreamEmotion> = listOf(DreamEmotion.PAZ),
        clarity: Int = 4,
        quality: Int = 4,
        deleted: Boolean = false
    ) = Dream(
        id = id,
        titulo = "Sueño $id",
        relato = "Relato $id",
        fechaHora = millisForDay(day, hour = hour, minute = 0),
        tipo = type,
        emociones = emotions,
        claridad = clarity,
        intensidad = 3,
        calidadSueno = quality,
        deleted = deleted
    )

    @Test
    fun `calculates streaks, best week, dream type distribution, heatmap, and sparse-data flag`() {
        val refNow = millisForDay(DayKey(2026, 5, 10), hour = 10)
        val dreams = listOf(
            makeDream("d1", DayKey(2026, 5, 8), type = DreamType.NORMAL, emotions = listOf(DreamEmotion.PAZ)),
            makeDream("d2", DayKey(2026, 5, 9), type = DreamType.LUCIDO, emotions = listOf(DreamEmotion.PAZ, DreamEmotion.ASOMBRO)),
            makeDream("d3", DayKey(2026, 5, 10), type = DreamType.LUCIDO, emotions = listOf(DreamEmotion.PAZ)),
            makeDream("d4", DayKey(2026, 4, 20), type = DreamType.PESADILLA, emotions = listOf(DreamEmotion.MIEDO)),
            makeDream("d_deleted", DayKey(2026, 5, 10), type = DreamType.PESADILLA, emotions = listOf(DreamEmotion.MIEDO), deleted = true)
        )

        val report = DreamStatisticsExtendedCalculator.calculate(
            dreams = dreams,
            referenceNowMillis = refNow,
            useCache = false
        )

        // Deleted dream excluded -> 4 active dreams -> sparse (<10)
        assertEquals(4, report.base.totalDreams)
        assertTrue(report.hasSparseData)
        assertEquals(3, report.currentStreakDays)
        assertEquals(3, report.longestStreakDays)
        assertEquals(DreamEmotion.PAZ, report.mostFrequentEmotion?.emotion)
        assertEquals(3, report.bestWeek?.totalCount)
        assertEquals(2, report.bestWeek?.lucidCount)

        // Donut distribution
        val lucidSlice = report.dreamTypeDistribution.first { it.type == DreamType.LUCIDO }
        assertEquals(2, lucidSlice.count)
        assertEquals(50f, lucidSlice.percentage, 0.1f)

        // 12-week heatmap = 84 days
        assertEquals(84, report.heatmapDays.size)
        assertEquals(4, report.heatmapDays.sumOf { it.count })
    }

    @Test
    fun `emotion range preset filters emotion bars to last 7 days vs all`() {
        val refNow = millisForDay(DayKey(2026, 5, 15), hour = 10)
        val dreams = listOf(
            makeDream("recent", DayKey(2026, 5, 14), emotions = listOf(DreamEmotion.ALEGRIA)),
            makeDream("older", DayKey(2026, 4, 1), emotions = listOf(DreamEmotion.NOSTALGIA))
        )

        val last7 = DreamStatisticsExtendedCalculator.calculate(
            dreams = dreams,
            emotionRange = EmotionRangePreset.DAYS_7,
            referenceNowMillis = refNow
        )
        assertEquals(listOf(DreamEmotion.ALEGRIA), last7.emotionBars.map { it.emotion })

        val all = DreamStatisticsExtendedCalculator.calculate(
            dreams = dreams,
            emotionRange = EmotionRangePreset.ALL,
            referenceNowMillis = refNow
        )
        assertEquals(2, all.emotionBars.size)
    }

    @Test
    fun `computes conditional RC, meditation, lucid by first alarm hour, and sleep sounds`() {
        val day = DayKey(2026, 5, 10)
        val nightStart = millisForDay(DayKey(2026, 5, 9), hour = 23, minute = 0)
        val morningAt = millisForDay(day, hour = 7, minute = 0)

        val dreams = listOf(
            makeDream("l1", day, hour = 7, type = DreamType.LUCIDO)
        )
        val rcLogs = listOf(
            RealityCheckLog(
                challengeId = "c1",
                challengeText = "Mira tus manos",
                scheduledAtMillis = morningAt,
                respondedAtMillis = morningAt,
                awareness = RealityCheckAwareness.ATTENTIVE,
                completed = true
            ),
            RealityCheckLog(
                challengeId = "c2",
                challengeText = "Salta",
                scheduledAtMillis = morningAt + 3600_000L,
                respondedAtMillis = morningAt + 3600_000L,
                awareness = RealityCheckAwareness.AUTOPILOT,
                completed = true
            )
        )
        val medSessions = listOf(
            MeditationSessionRecord(
                mode = MeditationMode.THIRD_EYE,
                soundscape = AmbientSoundscape.SOFT_RAIN,
                durationMinutes = 10,
                completedSeconds = 600,
                startedAtMillis = nightStart - 1800_000L,
                completedAtMillis = nightStart - 1200_000L
            )
        )
        val mornings = listOf(
            LucidMorningRecord(
                nightStartMillis = nightStart,
                recordedAtMillis = morningAt,
                wakeupCount = 1
            )
        )
        val sounds = listOf(
            SleepSoundEvent(
                recordedAtMillis = nightStart + 3600_000L,
                durationSeconds = 15,
                category = SleepSoundCategory.SNORE_BREATHING,
                yamnetLabel = "Ronquido",
                confidence = 0.8f,
                audioFilePath = ""
            )
        )

        val report = DreamStatisticsExtendedCalculator.calculate(
            dreams = dreams,
            referenceNowMillis = morningAt,
            realityCheckLogs = rcLogs,
            meditationSessions = medSessions,
            lucidMorningRecords = mornings,
            lucidNightConfig = LucidNightConfig(sleepLatencyMinutes = 30, firstDelayMinutes = 270), // 23:00 + 5h = 04:00
            sleepSoundEvents = sounds
        )

        assertEquals(1, report.realityChecksByDay.size)
        assertEquals(2, report.realityChecksByDay.first().completedCount)
        assertEquals(1, report.realityChecksByDay.first().attentiveCount)

        assertEquals(1, report.meditationMinutesByWeek.size)
        assertEquals(10f, report.meditationMinutesByWeek.first().totalMinutes, 0.01f)

        assertEquals(1, report.lucidByFirstAlarmHour.size)
        assertEquals(4, report.lucidByFirstAlarmHour.first().hourOfDay)
        assertEquals(100f, report.lucidByFirstAlarmHour.first().lucidRatePercent, 0.1f)

        assertEquals(1, report.sleepSoundsByType.size)
        assertEquals(SleepSoundCategory.SNORE_BREATHING, report.sleepSoundsByType.first().category)
    }

    @Test
    fun `cache returns hit for identical inputs and invalidates when dreams change`() {
        val refNow = millisForDay(DayKey(2026, 5, 10))
        val dreams = listOf(makeDream("c1", DayKey(2026, 5, 10)))

        DreamStatisticsExtendedCalculator.calculate(dreams = dreams, referenceNowMillis = refNow)
        assertFalse(DreamStatisticsExtendedCalculator.lastCacheHitForTest)

        DreamStatisticsExtendedCalculator.calculate(dreams = dreams, referenceNowMillis = refNow)
        assertTrue(DreamStatisticsExtendedCalculator.lastCacheHitForTest)

        val updated = dreams + makeDream("c2", DayKey(2026, 5, 9))
        DreamStatisticsExtendedCalculator.calculate(dreams = updated, referenceNowMillis = refNow)
        assertFalse(DreamStatisticsExtendedCalculator.lastCacheHitForTest)
    }

    @Test
    fun `sparse data flag turns false at 10 or more dreams and formats numbers in Spanish`() {
        val dreams = (1..10).map { i ->
            makeDream("d$i", DayKey(2026, 5, i))
        }
        val report = DreamStatisticsExtendedCalculator.calculate(dreams = dreams)
        assertFalse(report.hasSparseData)
        assertEquals("4,5", SpanishStatsFormat.formatDecimal(4.5f, 1))
        assertEquals("75 %", SpanishStatsFormat.formatPercent(75f))
    }
}
