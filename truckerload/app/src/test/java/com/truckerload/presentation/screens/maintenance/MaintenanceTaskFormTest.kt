package com.truckerload.presentation.screens.maintenance

import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MaintenanceTaskFormTest {

    @Test
    fun build_requiresTitle_andAtLeastOneTarget() {
        assertEquals("empty_title", (MaintenanceTaskForm.build(TaskDraft(), null, false) as MaintenanceTaskForm.Result.Error).key)
        assertEquals(
            "no_target",
            (MaintenanceTaskForm.build(TaskDraft(title = "Oil"), null, false) as MaintenanceTaskForm.Result.Error).key,
        )
    }

    @Test
    fun build_whicheverFirst_needsOdometerWithMiles() {
        val draft =
            TaskDraft(title = "Oil", intervalMiles = "15000", intervalDays = "180", odometerAtStart = "400000", startDate = "2026-10-01")
        val ok = MaintenanceTaskForm.build(draft, null, false, nowMillis = 10L) as MaintenanceTaskForm.Result.Ok
        assertEquals(MaintenanceReminderType.MILES, ok.task.reminderType)
        assertEquals(15_000.0, ok.task.intervalMiles!!, 0.0)
        assertEquals(180, ok.task.repeatIntervalDays)
        assertEquals("2026-10-01", ok.task.startDate)
        assertEquals("2027-03-30", ok.task.dueDate)
        assertEquals(
            "invalid_odometer",
            (MaintenanceTaskForm.build(draft.copy(odometerAtStart = ""), null, false) as MaintenanceTaskForm.Result.Error).key,
        )
    }

    @Test
    fun build_dateOnly_andEditingKeepsSnoozeWhenIntervalUnchanged() {
        val existing = MaintenanceTask(
            id = 9,
            title = "DOT",
            startDate = "2026-01-01",
            reminderType = MaintenanceReminderType.DATE,
            repeatIntervalDays = 365,
            dueDate = "2027-01-01",
            snoozeMiles = 500L,
        )
        val draft = TaskDraft.fromTask(existing, metric = false)
        val ok = MaintenanceTaskForm.build(draft, existing, false, nowMillis = 20L) as MaintenanceTaskForm.Result.Ok
        assertEquals(500L, ok.task.snoozeMiles)
        val cleared = MaintenanceTaskForm.build(
            draft.copy(intervalMiles = "1000", odometerAtStart = "1"),
            existing,
            false,
            20L,
        ) as MaintenanceTaskForm.Result.Ok
        assertEquals(0L, cleared.task.snoozeMiles)
        assertTrue(QuickReminder.OIL.miles == 15_000L)
    }
}
