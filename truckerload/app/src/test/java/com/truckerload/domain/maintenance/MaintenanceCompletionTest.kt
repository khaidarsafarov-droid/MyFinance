package com.truckerload.domain.maintenance

import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MaintenanceCompletionTest {

    private val today = LocalDate.of(2026, 12, 8)
    private val now = 1_700_000_000_000L

    @Test
    fun milesReminder_rollsForward_usingTheConfirmedOdometer() {
        val task = milesTask()
        val outcome = MaintenanceCompletion.apply(
            MaintenanceCompletion.Request(
                task = task,
                state = MaintenanceReminderPlanner.FireState(
                    fingerprint = MaintenanceReminderPlanner.fingerprint(task),
                    lastFiredCycleKey = "miles:2026-09-01:10000.0",
                ),
                today = today,
                estimatedOdometer = 110_000.0,
                confirmedOdometer = 112_500.0,
                nowMillis = now,
            ),
        )
        assertFalse(outcome.task.isCompleted)
        assertEquals("2026-12-08", outcome.task.startDate)
        assertEquals(112_500.0, outcome.task.odometerAtStart)
        assertEquals(10_000.0, outcome.task.intervalMiles)
        assertNull(outcome.task.notifiedAt)
        assertEquals(MaintenanceReminderPlanner.fingerprint(outcome.task), outcome.fireState.fingerprint)
        assertNull(outcome.fireState.lastFiredCycleKey)
    }

    @Test
    fun blankConfirmation_usesTheJournalEstimate() {
        val outcome = MaintenanceCompletion.apply(
            MaintenanceCompletion.Request(
                task = milesTask(),
                state = MaintenanceReminderPlanner.FireState(),
                today = today,
                estimatedOdometer = 110_000.0,
                confirmedOdometer = null,
                nowMillis = now,
            ),
        )
        assertEquals(110_000.0, outcome.task.odometerAtStart)
    }

    @Test
    fun oneShotDate_closesTheReminder() {
        val task = MaintenanceTask(
            id = 4L,
            title = "DOT inspection",
            startDate = "2026-01-01",
            reminderType = MaintenanceReminderType.DATE,
            dueDate = "2026-12-01",
        )
        val outcome = MaintenanceCompletion.apply(
            MaintenanceCompletion.Request(
                task = task,
                state = MaintenanceReminderPlanner.FireState(),
                today = today,
                estimatedOdometer = null,
                confirmedOdometer = null,
                nowMillis = now,
            ),
        )
        assertTrue(outcome.task.isCompleted)
        assertEquals(now, outcome.task.completedAt)
    }

    @Test
    fun repeatingDate_movesTheDueDate() {
        val task = MaintenanceTask(
            id = 4L,
            title = "DOT inspection",
            startDate = "2026-01-01",
            reminderType = MaintenanceReminderType.DATE,
            dueDate = "2026-12-01",
            repeatIntervalDays = 180,
        )
        val outcome = MaintenanceCompletion.apply(
            MaintenanceCompletion.Request(
                task = task,
                state = MaintenanceReminderPlanner.FireState(),
                today = today,
                estimatedOdometer = null,
                confirmedOdometer = 400_000.0,
                nowMillis = now,
            ),
        )
        assertFalse(outcome.task.isCompleted)
        assertEquals("2027-05-30", outcome.task.dueDate)
        assertEquals("2026-12-08", outcome.task.startDate)
    }

    private fun milesTask() = MaintenanceTask(
        id = 7L,
        title = "Oil change",
        startDate = "2026-09-01",
        reminderType = MaintenanceReminderType.MILES,
        intervalMiles = 10_000.0,
        odometerAtStart = 100_000.0,
        notifiedAt = 10L,
    )
}
