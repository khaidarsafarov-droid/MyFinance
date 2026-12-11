package com.truckerload.domain.maintenance

import com.truckerload.domain.maintenance.MaintenanceActions.OdometerWarning
import com.truckerload.domain.maintenance.MaintenanceMileageUseCase.ServiceMiles
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceDueState
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import com.truckerload.domain.model.OdometerCalibration
import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Maintenance redesign (Gemini review 1–8): rollover, states, whichever-first, snooze, odometer, YTD. */
class MaintenanceRedesignRulesTest {

    private val zone = ZoneId.of("America/New_York")
    private val today = LocalDate.of(2026, 12, 11)
    private val now = today.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

    private val oil = MaintenanceTask(
        id = 1L,
        title = "Oil change",
        startDate = "2026-10-01",
        reminderType = MaintenanceReminderType.MILES,
        intervalMiles = 15_000.0,
        odometerAtStart = 400_000.0,
        repeatIntervalDays = 180,
        dueDate = "2027-03-30",
    )

    // --- Rollover (point 1) ---

    @Test
    fun done_rollsOver_targetFromEnteredOdometer_andDateFromDoneDate() {
        val done = LocalDate.of(2026, 12, 10)
        val next = MaintenanceActions.complete(oil.copy(snoozeMiles = 500L, notifiedAt = 5L), done, 414_200L, true, now)
        assertFalse(next.isCompleted)
        assertEquals("2026-12-10", next.startDate)
        assertEquals(414_200.0, next.odometerAtStart!!, 0.0)
        assertEquals("2027-06-08", next.dueDate)
        assertEquals(0L, next.snoozeMiles)
        assertNull(next.notifiedAt)
        assertEquals(now, next.createdAt)
        assertNull(next.completedAt)
        assertEquals(429_200L, MaintenanceActions.nextTargetOdometer(next, 414_200L))
    }

    @Test
    fun done_withoutScheduling_completesTheReminder() {
        val next = MaintenanceActions.complete(oil, today, 414_200L, schedule = false, nowMillis = now)
        assertTrue(next.isCompleted)
        assertEquals(now, next.completedAt)
        assertEquals(oil.startDate, next.startDate)
    }

    @Test
    fun done_dateOnlyOneShot_cannotSchedule_andCompletes() {
        val dot =
            MaintenanceTask(title = "DOT", startDate = "2026-01-01", reminderType = MaintenanceReminderType.DATE, dueDate = "2026-12-01")
        assertFalse(MaintenanceActions.canSchedule(dot))
        assertTrue(MaintenanceActions.complete(dot, today, null, schedule = true, nowMillis = now).isCompleted)
        val yearly = dot.copy(repeatIntervalDays = 365)
        val next = MaintenanceActions.complete(yearly, today, null, schedule = true, nowMillis = now)
        assertFalse(next.isCompleted)
        assertEquals("2027-12-11", next.dueDate)
        assertEquals(MaintenanceReminderType.DATE, next.reminderType)
    }

    // --- Odometer validation (point 1) ---

    @Test
    fun odometerWarnings_belowPrevious_andFarFromEstimate() {
        assertEquals(setOf(OdometerWarning.BELOW_PREVIOUS), MaintenanceActions.odometerWarnings(399_000L, 400_000L, 399_500L))
        assertEquals(setOf(OdometerWarning.FAR_FROM_ESTIMATE), MaintenanceActions.odometerWarnings(470_001L, 400_000L, 420_000L))
        assertEquals(emptySet<OdometerWarning>(), MaintenanceActions.odometerWarnings(470_000L, 400_000L, 420_000L))
        assertEquals(
            setOf(OdometerWarning.BELOW_PREVIOUS, OdometerWarning.FAR_FROM_ESTIMATE),
            MaintenanceActions.odometerWarnings(100L, 400_000L, 420_000L),
        )
        assertEquals(emptySet<OdometerWarning>(), MaintenanceActions.odometerWarnings(null, 400_000L, 420_000L))
    }

    // --- Due states (point 7) ---

    @Test
    fun dueStates_normal_dueSoon_overdue_byMiles() {
        val noDate = oil.copy(dueDate = null, repeatIntervalDays = null)
        val ok = MaintenanceDueRules.progress(noDate, ServiceMiles(13_999L, 3), today)
        assertEquals(MaintenanceDueState.OK, ok.dueState)
        val soon = MaintenanceDueRules.progress(noDate, ServiceMiles(14_000L, 3), today)
        assertEquals(MaintenanceDueState.DUE_SOON, soon.dueState)
        assertEquals(1_000.0, soon.milesRemaining!!, 0.0)
        val over = MaintenanceDueRules.progress(noDate, ServiceMiles(15_420L, 3), today)
        assertEquals(MaintenanceDueState.OVERDUE, over.dueState)
        assertTrue(over.isDue)
        assertEquals(420.0, over.milesOverdue!!, 0.0)
        assertEquals(0.0, over.milesRemaining!!, 0.0)
    }

    @Test
    fun dueStates_byDays() {
        val dot =
            MaintenanceTask(title = "DOT", startDate = "2026-01-01", reminderType = MaintenanceReminderType.DATE, dueDate = "2026-12-25")
        assertEquals(MaintenanceDueState.DUE_SOON, MaintenanceDueRules.progress(dot, ServiceMiles(0, 0), today).dueState)
        assertEquals(
            MaintenanceDueState.OK,
            MaintenanceDueRules.progress(dot.copy(dueDate = "2026-12-26"), ServiceMiles(0, 0), today.minusDays(1)).dueState,
        )
        val late = MaintenanceDueRules.progress(dot.copy(dueDate = "2026-12-01"), ServiceMiles(0, 0), today)
        assertEquals(MaintenanceDueState.OVERDUE, late.dueState)
        assertEquals(-10L, late.daysRemaining)
        assertEquals(1f, late.progressFraction, 0f)
    }

    // --- Whichever comes first (point 7) ---

    @Test
    fun whicheverFirst_dateHitsBeforeMiles() {
        val task = oil.copy(dueDate = "2026-12-01")
        val p = MaintenanceDueRules.progress(task, ServiceMiles(2_000L, 1), today)
        assertEquals(MaintenanceDueState.OVERDUE, p.dueState)
        assertEquals(13_000.0, p.milesRemaining!!, 0.0)
    }

    @Test
    fun whicheverFirst_milesHitBeforeDate() {
        val p = MaintenanceDueRules.progress(oil, ServiceMiles(15_000L, 9), today)
        assertEquals(MaintenanceDueState.OVERDUE, p.dueState)
        assertTrue(p.daysRemaining!! > 14)
    }

    @Test
    fun progress_usesTruckOdometerWhenGiven() {
        val p = MaintenanceDueRules.progress(oil.copy(dueDate = null), ServiceMiles(0L, 2), today, currentOdometer = 410_000L)
        assertEquals(10_000.0, p.milesDrivenSinceStart, 0.0)
        assertEquals(5_000.0, p.milesRemaining!!, 0.0)
        assertEquals(410_000.0, p.estimatedOdometer!!, 0.0)
    }

    @Test
    fun mostUrgent_prefersOverdueThenDueSoon() {
        val a = MaintenanceDueRules.progress(oil.copy(id = 1, dueDate = null), ServiceMiles(1_000L, 1), today)
        val b = MaintenanceDueRules.progress(oil.copy(id = 2, dueDate = null), ServiceMiles(14_500L, 1), today)
        val c = MaintenanceDueRules.progress(oil.copy(id = 3, dueDate = "2026-12-01"), ServiceMiles(0L, 0), today)
        assertEquals(3L, MaintenanceDueRules.mostUrgent(listOf(a, b, c))!!.task.id)
        assertEquals(2L, MaintenanceDueRules.mostUrgent(listOf(a, b))!!.task.id)
        assertNull(MaintenanceDueRules.mostUrgent(emptyList()))
    }

    // --- Snooze (point 2) ---

    @Test
    fun snooze_pushesMilesPastLaterOfTargetAndNow_andDatePastLaterOfDueAndToday() {
        val task = oil.copy(dueDate = "2026-12-01")
        val overdue = MaintenanceActions.snooze(task, currentOdometer = 416_000L, today = today, nowMillis = now)
        assertEquals(1_500L, overdue.snoozeMiles)
        assertEquals("2026-12-18", overdue.dueDate)
        assertEquals(400_000.0, overdue.odometerAtStart!!, 0.0)
        val after = MaintenanceDueRules.progress(overdue, ServiceMiles(0, 0), today, 416_000L)
        assertEquals(MaintenanceDueState.DUE_SOON, after.dueState)
        assertEquals(500.0, after.milesRemaining!!, 0.0)
        val ahead = MaintenanceActions.snooze(oil.copy(dueDate = "2027-01-31"), currentOdometer = 405_000L, today = today, nowMillis = now)
        assertEquals(500L, ahead.snoozeMiles)
        assertEquals("2027-02-07", ahead.dueDate)
        val target = MaintenanceDueRules.progress(ahead, ServiceMiles(0, 0), today, 405_000L).targetOdometer
        assertEquals(415_500.0, target!!, 0.0)
    }

    // --- Calibration estimate (point 6) ---

    @Test
    fun odometer_newestAnchorWins_andAddsLoadsFinishedAfterIt() {
        val calAt = LocalDate.of(2026, 12, 5).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val anchors = MaintenanceOdometer.anchors(
            tasks = listOf(oil.copy(createdAt = LocalDate.of(2026, 10, 1).atTime(9, 0).atZone(zone).toInstant().toEpochMilli())),
            archive = emptyList(),
            calibration = OdometerCalibration(value = 420_000L, at = calAt),
            zoneId = zone,
        )
        val latest = MaintenanceOdometer.latest(anchors)!!
        assertEquals(420_000L, latest.value)
        val loads = listOf(
            load("before", 700.0, "2026-12-01", lastDel = ms("2026-12-04", 18)),
            load("after", 900.0, "2026-12-06", lastDel = ms("2026-12-07", 15)),
            load("running", 600.0, "2026-12-12"),
        )
        assertEquals(420_900L, MaintenanceOdometer.estimate(latest, loads, now, zone))
        assertEquals(421_250L, MaintenanceOdometer.estimate(latest, ServiceMiles(1_250L, 2)))
    }

    @Test
    fun odometer_visitNewerThanCalibrationWins() {
        val cal = OdometerCalibration(value = 420_000L, at = ms("2026-12-01", 8))
        val visit = MaintenanceArchiveEntry(
            serviceName = "Speedco",
            serviceDate = "2026-12-09",
            description = "Oil",
            amount = Money(10_000),
            createdAt = ms("2026-12-09", 16),
            odometer = 423_100L,
        )
        val latest = MaintenanceOdometer.latest(MaintenanceOdometer.anchors(emptyList(), listOf(visit), cal, zone))
        assertEquals(423_100L, latest!!.value)
        assertNull(MaintenanceOdometer.latest(emptyList()))
    }

    // --- YTD and visit odometers (points 3–4) ---

    @Test
    fun yearToDate_sumsOnlyThisYearsVisits_exactly() {
        val rows = listOf(
            entry(1, "2026-03-01", 1L, 10_010, odo = 380_000L),
            entry(2, "2026-03-01", 1L, 5_005, odo = 380_000L),
            entry(3, "2026-11-20", 2L, 20_000, odo = 412_500L),
            entry(4, "2025-12-30", 3L, 99_999),
        )
        val visits = MaintenanceVisits.group(rows)
        val ytd = MaintenanceVisits.yearToDate(visits, 2026)
        assertEquals(Money(35_015), ytd.total)
        assertEquals(2, ytd.visitCount)
        val nov = visits.first { it.createdAt == 2L }
        assertEquals(32_500L, MaintenanceVisits.milesSincePrevious(nov, visits))
        assertNull(MaintenanceVisits.milesSincePrevious(visits.first { it.createdAt == 1L }, visits))
        assertEquals(0, MaintenanceVisits.yearToDate(visits, 2024).visitCount)
    }

    @Test
    fun category_inferredFromTitle_andFilter() {
        assertEquals(MaintenanceCategory.OIL, MaintenanceCategory.infer("Oil change"))
        assertEquals(MaintenanceCategory.OIL, MaintenanceCategory.infer("Замена масла"))
        assertEquals(MaintenanceCategory.TIRES, MaintenanceCategory.infer("Tires rotation"))
        assertEquals(MaintenanceCategory.INSPECTION, MaintenanceCategory.infer("Annual DOT inspection"))
        assertEquals(MaintenanceCategory.OTHER, MaintenanceCategory.infer("Wash"))
        assertEquals(MaintenanceCategory.OIL, MaintenanceCategory.infer("ТО"))
        assertEquals(MaintenanceCategory.OIL, MaintenanceCategory.infer("ТО-1"))
        assertEquals(MaintenanceCategory.OIL, MaintenanceCategory.infer("то-2 плановое"))
        // "то" inside other words is not oil.
        assertEquals(MaintenanceCategory.TIRES, MaintenanceCategory.infer("авто-шины"))
        assertEquals(MaintenanceCategory.OTHER, MaintenanceCategory.infer("автоэлектрика"))
        assertEquals(MaintenanceCategory.REPAIR, MaintenanceCategory.infer("Тормозные колодки"))
        assertEquals(MaintenanceCategory.REPAIR, MaintenanceCategory.infer("Тормоза"))
        assertEquals(MaintenanceCategory.OTHER, MaintenanceCategory.fromKey(null))
        val visits = MaintenanceVisits.group(listOf(entry(1, "2026-01-01", 1L, 1, cat = "tires"), entry(2, "2026-01-02", 2L, 1)))
        assertEquals(1, MaintenanceVisits.filter(visits, MaintenanceCategory.TIRES).size)
        assertEquals(2, MaintenanceVisits.filter(visits, null).size)
    }

    private fun ms(date: String, hour: Int) = LocalDate.parse(date).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun load(id: String, miles: Double, date: String, lastDel: Long? = null) =
        MaintenanceMileageUseCase.LoadInput(tripId = id, id = id, miles = miles, date = date, lastDelMillis = lastDel)

    private fun entry(id: Long, date: String, createdAt: Long, cents: Long, odo: Long? = null, cat: String = "other") =
        MaintenanceArchiveEntry(
            id = id,
            serviceName = "Shop",
            serviceDate = date,
            description = "Item $id",
            amount = Money(cents),
            createdAt = createdAt,
            odometer = odo,
            category = cat,
        )
}
