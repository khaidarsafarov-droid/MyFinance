package com.truckerload.domain.maintenance

import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MaintenanceEitherProgressTest {

    private val today = LocalDate.of(2026, 12, 8)

    @Test
    fun milesDue_beforeTheDate_isDue() {
        val progress = MaintenanceEitherProgress.progress(
            task = either(interval = 10_000.0, due = "2027-06-01", repeat = 180),
            counted = MaintenanceMileageUseCase.ServiceMiles(10_000L, 2),
            today = today,
        )
        assertTrue(progress.isDue)
        assertFalse(progress.isDueSoon)
    }

    @Test
    fun dateDue_beforeTheMiles_isDue() {
        val progress = MaintenanceEitherProgress.progress(
            task = either(interval = 25_000.0, due = "2026-12-01", repeat = 180),
            counted = MaintenanceMileageUseCase.ServiceMiles(1_000L, 1),
            today = today,
        )
        assertTrue(progress.isDue)
        assertEquals(-7L, progress.daysRemaining)
    }

    @Test
    fun insideEitherBand_isSoon() {
        val progress = MaintenanceEitherProgress.progress(
            task = either(interval = 25_000.0, due = "2026-12-12", repeat = 180),
            counted = MaintenanceMileageUseCase.ServiceMiles(1_000L, 1),
            today = today,
        )
        assertFalse(progress.isDue)
        assertTrue(progress.isDueSoon)
    }

    @Test
    fun done_resetsBothClocks() {
        val task = either(interval = 25_000.0, due = "2026-12-01", repeat = 180)
        val (next, _) = MaintenanceReminderPlanner.afterDone(
            task = task,
            state = MaintenanceReminderPlanner.FireState(),
            today = today,
            estimatedOdometer = 125_000.0,
            nowMillis = 1_700_000_000_000L,
        )
        assertEquals("2026-12-08", next.startDate)
        assertEquals(125_000.0, next.odometerAtStart)
        assertEquals("2027-06-06", next.dueDate)
        assertFalse(next.isCompleted)
    }

    private fun either(interval: Double, due: String, repeat: Int) = MaintenanceTask(
        id = 4L,
        title = "Oil change",
        startDate = "2026-06-01",
        reminderType = MaintenanceReminderType.MILES_OR_DATE,
        intervalMiles = interval,
        odometerAtStart = 100_000.0,
        dueDate = due,
        repeatIntervalDays = repeat,
    )
}
