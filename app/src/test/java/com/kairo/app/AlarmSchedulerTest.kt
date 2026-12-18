package com.kairo.app

import com.kairo.app.data.model.Priority
import com.kairo.app.data.model.Task
import com.kairo.app.data.model.TaskSection
import com.kairo.app.feature.tasks.alarm.AlarmScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AlarmSchedulerTest {

    @Test
    fun testCalculateTriggerMillis_specificDateAnd12HourTime() {
        val trigger = AlarmScheduler.calculateTriggerMillis(
            dueDate = "2026-10-25",
            dueTime = "10:30 AM",
            dueDateMillis = null
        )

        assertNotNull(trigger)
        val cal = Calendar.getInstance().apply { timeInMillis = trigger!! }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.OCTOBER, cal.get(Calendar.MONTH))
        assertEquals(25, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(10, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, cal.get(Calendar.MINUTE))
        assertEquals(0, cal.get(Calendar.SECOND))
    }

    @Test
    fun testCalculateTriggerMillis_evening12HourPM() {
        val trigger = AlarmScheduler.calculateTriggerMillis(
            dueDate = "2026-10-25",
            dueTime = "7:45 PM",
            dueDateMillis = null
        )

        assertNotNull(trigger)
        val cal = Calendar.getInstance().apply { timeInMillis = trigger!! }
        assertEquals(19, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(45, cal.get(Calendar.MINUTE))
    }

    @Test
    fun testCalculateTriggerMillis_24HourTime() {
        val trigger = AlarmScheduler.calculateTriggerMillis(
            dueDate = "2026-10-25",
            dueTime = "21:15",
            dueDateMillis = null
        )

        assertNotNull(trigger)
        val cal = Calendar.getInstance().apply { timeInMillis = trigger!! }
        assertEquals(21, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(15, cal.get(Calendar.MINUTE))
    }

    @Test
    fun testCalculateTriggerMillis_defaultMorningWhenNoTime() {
        val trigger = AlarmScheduler.calculateTriggerMillis(
            dueDate = "Tomorrow",
            dueTime = null,
            dueDateMillis = null
        )

        assertNotNull(trigger)
        val cal = Calendar.getInstance().apply { timeInMillis = trigger!! }
        assertEquals(9, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, cal.get(Calendar.MINUTE))
    }

    @Test
    fun testCalculateTriggerMillis_withDueDateMillis() {
        val explicitCal = Calendar.getInstance().apply {
            set(2027, Calendar.JANUARY, 15, 0, 0, 0)
        }
        val trigger = AlarmScheduler.calculateTriggerMillis(
            dueDate = "Irrelevant string",
            dueTime = "11:00 AM",
            dueDateMillis = explicitCal.timeInMillis
        )

        assertNotNull(trigger)
        val cal = Calendar.getInstance().apply { timeInMillis = trigger!! }
        assertEquals(2027, cal.get(Calendar.YEAR))
        assertEquals(Calendar.JANUARY, cal.get(Calendar.MONTH))
        assertEquals(15, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(11, cal.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun testResolveEffectiveTriggerMillis_completedOrSnapshotReturnsNull() {
        val now = System.currentTimeMillis()
        val futureMillis = now + 3_600_000L
        val completed = Task(
            id = "task-completed",
            title = "Done",
            dueDate = "Today",
            dueDateMillis = futureMillis,
            dueTime = "23:59",
            isCompleted = true
        )
        assertNull(AlarmScheduler.resolveEffectiveTriggerMillis(completed, now))

        val snapshot = Task(
            id = "snapshot_master_123",
            title = "Past Snapshot",
            dueDate = "Dec 18",
            dueDateMillis = futureMillis,
            dueTime = "23:59",
            isCompleted = false
        )
        assertNull(AlarmScheduler.resolveEffectiveTriggerMillis(snapshot, now))
    }

    @Test
    fun testResolveEffectiveTriggerMillis_snoozeTakesPrecedenceOverFutureDueDate() {
        val now = 1_800_000_000_000L
        val snoozeTarget = now + 5 * 60_000L
        val tomorrowMillis = now + 24 * 60 * 60_000L

        val task = Task(
            id = "task-snoozed-future",
            title = "Call Mom",
            priority = Priority.HIGH,
            dueDate = "Tomorrow",
            dueDateMillis = tomorrowMillis,
            dueTime = "21:00",
            snoozeUntilMillis = snoozeTarget,
            section = TaskSection.TODAY
        )

        val effective = AlarmScheduler.resolveEffectiveTriggerMillis(task, now)
        assertEquals(snoozeTarget, effective)
    }

    @Test
    fun testResolveEffectiveTriggerMillis_expiredSnoozeFallsBackToScheduledTrigger() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 20, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val now = cal.timeInMillis - 4 * 3_600_000L
        val expiredSnooze = now - 120_000L // 2 mins ago, beyond 60s grace

        val task = Task(
            id = "task-expired-snooze",
            title = "Meeting",
            dueDate = "Dec 20",
            dueDateMillis = cal.timeInMillis,
            dueTime = "14:30",
            snoozeUntilMillis = expiredSnooze
        )

        val effective = AlarmScheduler.resolveEffectiveTriggerMillis(task, now)
        assertEquals(cal.timeInMillis, effective)
    }

    @Test
    fun testResolveEffectiveTriggerMillis_pastRecurringTaskAdvancesToNextMatchingOccurrence() {
        val dec18Morning = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 18, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dec10Past = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 9, 0, 0)
            set(2026, Calendar.DECEMBER, 10)
            set(Calendar.MILLISECOND, 0)
        }

        // Dec 18, 2026 is a Friday; recurring MON,WED,SUN at 21:00 should resolve to Dec 20 (Sunday) 21:00
        val task = Task(
            id = "task-recurring-gap",
            title = "Gym",
            dueDate = "Dec 10",
            dueDateMillis = dec10Past.timeInMillis,
            dueTime = "21:00",
            repeatType = "DAYS",
            repeatDays = "MON,WED,SUN"
        )

        val effective = AlarmScheduler.resolveEffectiveTriggerMillis(task, dec18Morning.timeInMillis)
        assertNotNull(effective)
        val expectedCal = Calendar.getInstance().apply { timeInMillis = effective!! }
        assertEquals(2026, expectedCal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, expectedCal.get(Calendar.MONTH))
        assertEquals(20, expectedCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(21, expectedCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, expectedCal.get(Calendar.MINUTE))
    }

    @Test
    fun testIsCalendarDayMatchingRecurrence_supportsDaysAndMonthlyDates() {
        val dec20Sun = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 20, 12, 0, 0) }
        val dec18Fri = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 18, 12, 0, 0) }

        assertTrue(AlarmScheduler.isCalendarDayMatchingRecurrence(dec20Sun, "DAYS", "SUN,WED", null))
        assertFalse(AlarmScheduler.isCalendarDayMatchingRecurrence(dec18Fri, "DAYS", "SUN,WED", null))
        assertTrue(AlarmScheduler.isCalendarDayMatchingRecurrence(dec18Fri, "MONTHLY_DATES", null, "5,18,28"))
        assertFalse(AlarmScheduler.isCalendarDayMatchingRecurrence(dec20Sun, "MONTHLY_DATES", null, "5,18,28"))
    }
}
