package com.example

import com.example.domain.model.SleepSoundCategory
import com.example.domain.model.SleepSoundCleanupPlanner
import com.example.domain.model.SleepSoundEvent
import com.example.domain.model.SleepSoundMonitorConfig
import com.example.domain.model.SleepSoundRetentionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepSoundAutoCleanupTest {

    private val dayMillis = 86_400_000L
    private val mbBytes = 1024L * 1024L
    private val now = 1_760_000_000_000L

    private fun event(
        id: String,
        ageDays: Long,
        category: SleepSoundCategory = SleepSoundCategory.HUMAN_VOICE,
        starred: Boolean = false
    ) = SleepSoundEvent(
        id = id,
        recordedAtMillis = now - ageDays * dayMillis,
        durationSeconds = 15,
        category = category,
        yamnetLabel = category.displayName,
        confidence = 0.8f,
        audioFilePath = "/tmp/$id.wav",
        starred = starred
    )

    @Test
    fun `age retention deletes only non-starred clips older than selected policy`() {
        val events = listOf(
            event("old_normal", ageDays = 10),
            event("old_starred", ageDays = 10, starred = true),
            event("recent_normal", ageDays = 2)
        )

        val plan7Days = SleepSoundCleanupPlanner.plan(
            events = events,
            config = SleepSoundMonitorConfig(retentionPolicy = SleepSoundRetentionPolicy.DAYS_7),
            nowMillis = now,
            fileSizeProvider = { 10L * mbBytes }
        )

        val deletedIds = plan7Days.eventsToDelete.map { it.id }.toSet()
        assertEquals(setOf("old_normal"), deletedIds)
        assertEquals(1, plan7Days.deletedByAgeCount)
        assertFalse("Starred clip must never be auto-deleted", "old_starred" in deletedIds)
    }

    @Test
    fun `manual retention policy never deletes by age`() {
        val events = listOf(
            event("very_old", ageDays = 400),
            event("old_unid", ageDays = 200, category = SleepSoundCategory.UNIDENTIFIED)
        )

        val plan = SleepSoundCleanupPlanner.plan(
            events = events,
            config = SleepSoundMonitorConfig(retentionPolicy = SleepSoundRetentionPolicy.MANUAL),
            nowMillis = now,
            fileSizeProvider = { 5L * mbBytes }
        )

        assertTrue(plan.eventsToDelete.isEmpty())
        assertEquals(0, plan.deletedByAgeCount)
    }

    @Test
    fun `storage limit prioritizes UNIDENTIFIED then oldest and protects starred clips`() {
        val events = listOf(
            event("starred_old", ageDays = 5, category = SleepSoundCategory.UNIDENTIFIED, starred = true),
            event("voice_oldest", ageDays = 4, category = SleepSoundCategory.HUMAN_VOICE),
            event("voice_newer", ageDays = 1, category = SleepSoundCategory.HUMAN_VOICE),
            event("unid_newest", ageDays = 0, category = SleepSoundCategory.UNIDENTIFIED)
        )

        // Each clip = 200 MB -> total 800 MB, limit 500 MB (must free at least 300 MB -> delete 2 clips)
        val plan = SleepSoundCleanupPlanner.plan(
            events = events,
            config = SleepSoundMonitorConfig(
                retentionPolicy = SleepSoundRetentionPolicy.MANUAL,
                maxStorageMb = 500
            ),
            nowMillis = now,
            fileSizeProvider = { 200L * mbBytes }
        )

        val deletedIds = plan.eventsToDelete.map { it.id }.toSet()
        assertEquals(2, plan.deletedByStorageLimitCount)
        // First unid_newest (UNIDENTIFIED, not starred), then voice_oldest (oldest non-starred)
        assertEquals(setOf("unid_newest", "voice_oldest"), deletedIds)
        assertFalse("Starred clip must survive storage cap", "starred_old" in deletedIds)
        assertEquals(400L * mbBytes, plan.remainingBytes)
    }

    @Test
    fun `24h wake-up review purge deletes unmarked clips from ended night only after deadline`() {
        val nightEnded = now - 25L * 3_600_000L
        val events = listOf(
            event("night_unmarked", ageDays = 2),
            event("night_starred", ageDays = 2, starred = true),
            event("after_night", ageDays = 0)
        )

        val expiredConfig = SleepSoundMonitorConfig(
            retentionPolicy = SleepSoundRetentionPolicy.MANUAL,
            deleteUnmarkedAfterWake = true,
            pendingWakeCleanupNightEndedAtMillis = nightEnded,
            pendingWakeCleanupDeadlineMillis = nightEnded + SleepSoundMonitorConfig.WAKE_CLEANUP_WINDOW_MILLIS
        )

        val expiredPlan = SleepSoundCleanupPlanner.plan(
            events = events,
            config = expiredConfig,
            nowMillis = now,
            fileSizeProvider = { 1L * mbBytes }
        )

        assertEquals(listOf("night_unmarked"), expiredPlan.eventsToDelete.map { it.id })
        assertEquals(1, expiredPlan.deletedByWakeWindowCount)
        assertTrue(expiredPlan.shouldClearWakeWindow)

        // Before deadline expires, nothing is deleted yet
        val activePlan = SleepSoundCleanupPlanner.plan(
            events = events,
            config = expiredConfig.copy(
                pendingWakeCleanupDeadlineMillis = now + 3_600_000L
            ),
            nowMillis = now,
            fileSizeProvider = { 1L * mbBytes }
        )
        assertTrue(activePlan.eventsToDelete.isEmpty())
        assertFalse(activePlan.shouldClearWakeWindow)
    }

    @Test
    fun `spanish storage formatter uses Spanish decimal separator`() {
        val mbText = SleepSoundCleanupPlanner.formatStorageBytesEs((2.5 * mbBytes).toLong())
        assertEquals("2,5 MB", mbText)

        val kbText = SleepSoundCleanupPlanner.formatStorageBytesEs(12L * 1024L)
        assertEquals("12 KB", kbText)
    }

    @Test
    fun `retention policy enum covers 1, 3, 7, 30 days and manual`() {
        val daysList = SleepSoundRetentionPolicy.entries.map { it.days }
        assertEquals(listOf(1, 3, 7, 30, null), daysList)
        assertEquals("Hasta que yo los borre", SleepSoundRetentionPolicy.MANUAL.label)
        assertEquals(500, SleepSoundMonitorConfig.DEFAULT_MAX_STORAGE_MB)
    }
}
