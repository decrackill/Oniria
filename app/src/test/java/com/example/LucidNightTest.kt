package com.example

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.AlarmScheduleResult
import com.example.alarm.LucidAlarmScheduler
import com.example.alarm.LucidBootReceiver
import com.example.data.preferences.LucidNightRepository
import com.example.domain.model.LucidNightConfig
import com.example.domain.model.LucidNightPlanner
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LucidNightTest {

    private fun calendarMillis(hour: Int, minute: Int, dayOffset: Int = 0): Long {
        return Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 15, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, dayOffset)
        }.timeInMillis
    }

    @Test
    fun `preview plan computes 15 min latency plus 5h first alarm and 90 min intervals capped by final deadline`() {
        val bedTime = calendarMillis(22, 45)
        val config = LucidNightConfig(
            sleepLatencyMinutes = 15,
            firstDelayMinutes = 300, // 5h -> sleep at 23:00, alarm 1 at 04:00
            maxWakeups = 3,
            finalWakeHour = 7,
            finalWakeMinute = 30
        )

        val plan = LucidNightPlanner.buildPreviewPlan(bedTime, config)

        assertEquals(calendarMillis(23, 0), plan.sleepOnsetMillis)
        assertEquals(calendarMillis(7, 30, dayOffset = 1), plan.finalDeadlineMillis)
        assertEquals(4, plan.alarms.size)
        assertEquals(calendarMillis(4, 0, dayOffset = 1), plan.alarms[0].triggerAtMillis)
        assertEquals("Primera alarma", plan.alarms[0].label)
        assertEquals(calendarMillis(5, 30, dayOffset = 1), plan.alarms[1].triggerAtMillis)
        assertEquals("Segunda alarma", plan.alarms[1].label)
        assertEquals(calendarMillis(7, 0, dayOffset = 1), plan.alarms[2].triggerAtMillis)
        assertEquals("Alarma final", plan.alarms[2].label)
        assertEquals(calendarMillis(7, 30, dayOffset = 1), plan.alarms[3].triggerAtMillis)
        assertTrue(plan.alarms[3].isFinalDeadline)
        assertEquals("Alarma final (límite)", plan.alarms[3].label)

        val twoWakeupsPlan = LucidNightPlanner.buildPreviewPlan(
            bedTime,
            config.copy(maxWakeups = 2)
        )
        assertEquals(listOf("Primera alarma", "Segunda alarma", "Alarma final"), twoWakeupsPlan.alarms.map { it.label })
    }

    @Test
    fun `back to sleep adds sleep latency again plus 90 min cycle and respects final deadline`() {
        val bedTime = calendarMillis(23, 0)
        val config = LucidNightConfig(
            sleepLatencyMinutes = 15,
            firstDelayMinutes = 300,
            maxWakeups = 3,
            finalWakeHour = 8,
            finalWakeMinute = 0
        )
        val session = LucidNightPlanner.startSession(bedTime, config)
        assertEquals(calendarMillis(4, 15, dayOffset = 1), session.nextAlarmAtMillis)

        // User wakes at 04:20 and taps "Volver a dormir" -> 04:20 + 15 min + 90 min = 06:05
        val wake1Now = calendarMillis(4, 20, dayOffset = 1)
        val second = LucidNightPlanner.scheduleBackToSleep(session, wake1Now)
        assertNotNull(second)
        second!!
        assertEquals(2, second.currentWakeupIndex)
        assertEquals(calendarMillis(6, 5, dayOffset = 1), second.nextAlarmAtMillis)

        // User wakes at 07:00 and taps "Volver a dormir" -> 07:00 + 105 min = 08:45, clamped to 08:00 final deadline
        val wake2Now = calendarMillis(7, 0, dayOffset = 1)
        val third = LucidNightPlanner.scheduleBackToSleep(second, wake2Now)
        assertNotNull(third)
        third!!
        assertEquals(calendarMillis(8, 0, dayOffset = 1), third.nextAlarmAtMillis)
        assertTrue(third.isFinalAlarm)

        // After final alarm, no further wakeups are scheduled
        assertNull(LucidNightPlanner.scheduleBackToSleep(third, calendarMillis(8, 0, dayOffset = 1)))
    }

    @Test
    fun `mild affirmation text matches required phrase`() {
        assertEquals(
            "La próxima vez que sueñe, me daré cuenta de que estoy soñando",
            LucidNightConfig.MILD_AFFIRMATION
        )
    }

    @Test
    fun `scheduler uses AlarmManager setAlarmClock and boot receiver restores persisted alarm`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        ShadowAlarmManager.setCanScheduleExactAlarms(true)

        val scheduler = LucidAlarmScheduler(context)
        val repository = LucidNightRepository(context)
        repository.clearSession()

        val futureTrigger = System.currentTimeMillis() + 6 * 60 * 60_000L
        val session = LucidNightPlanner.startSession(
            nowMillis = System.currentTimeMillis(),
            config = LucidNightConfig()
        ).copy(nextAlarmAtMillis = futureTrigger)
        repository.saveSession(session)

        val result = scheduler.scheduleAlarmClock(futureTrigger)
        assertTrue(result is AlarmScheduleResult.Scheduled)
        assertEquals(futureTrigger, alarmManager.nextAlarmClock?.triggerTime)

        // Simulate reboot clearing AlarmManager queue
        scheduler.cancelScheduledAlarm()
        assertNull(alarmManager.nextAlarmClock)

        // Boot receiver restores alarm from DataStore
        LucidBootReceiver.restoreActiveAlarm(context)
        assertEquals(futureTrigger, alarmManager.nextAlarmClock?.triggerTime)

        // Clean up
        scheduler.cancelScheduledAlarm()
        repository.clearSession()
    }

    @Test
    fun `bedTime and hasAlarmRung persist across repository recreation and reset on back to sleep`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val repo1 = LucidNightRepository(context)
        repo1.clearSession()

        val bedTime = calendarMillis(23, 12)
        val initialSession = LucidNightPlanner.startSession(
            nowMillis = bedTime,
            config = LucidNightConfig()
        )
        assertFalse(initialSession.hasAlarmRung)
        repo1.saveSession(initialSession)

        // App restarts -> new repository reads persisted bedTime and hasAlarmRung = false
        val repoAfterRestart = LucidNightRepository(context)
        val loadedBeforeAlarm = repoAfterRestart.getSession()
        assertTrue(loadedBeforeAlarm.isActive)
        assertEquals(bedTime, loadedBeforeAlarm.bedTimeMillis)
        assertFalse(loadedBeforeAlarm.hasAlarmRung)

        // Alarm fires -> markAlarmRung persists true
        repoAfterRestart.markAlarmRung()
        val loadedAfterAlarm = LucidNightRepository(context).getSession()
        assertTrue(loadedAfterAlarm.hasAlarmRung)
        assertEquals(bedTime, loadedAfterAlarm.bedTimeMillis)

        // User taps "Volver a dormir" -> next cycle resets hasAlarmRung to false while keeping bedTime
        val nextSession = LucidNightPlanner.scheduleBackToSleep(
            loadedAfterAlarm,
            calendarMillis(4, 30, dayOffset = 1)
        )
        assertNotNull(nextSession)
        nextSession!!
        assertFalse(nextSession.hasAlarmRung)
        assertEquals(bedTime, nextSession.bedTimeMillis)

        repoAfterRestart.clearSession()
    }
}
