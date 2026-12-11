package com.truckerload.domain.maintenance

import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** ТО miles count only loads **completed after** the service moment (and already finished). */
class MaintenanceMileageUseCaseTest {

    private val zone = ZoneId.of("America/New_York")

    private fun at(date: String, hour: Int, minute: Int = 0): Long =
        LocalDate.parse(date).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun oilChange(startDate: String, createdAt: Long) = MaintenanceTask(
        title = "Oil change",
        startDate = startDate,
        reminderType = MaintenanceReminderType.MILES,
        intervalMiles = 15_000.0,
        odometerAtStart = 930_293.0,
        createdAt = createdAt,
    )

    private fun progress(task: MaintenanceTask, loads: List<MaintenanceMileageUseCase.LoadInput>, now: Long) =
        MaintenanceMileageUseCase.progressForTask(task, loads, now, zone)

    private fun delLoad(tripId: String, miles: Double, date: String, lastDel: Long) = MaintenanceMileageUseCase.LoadInput(
        tripId = tripId,
        id = tripId,
        miles = miles,
        date = date,
        lastDelMillis = lastDel,
    )

    private fun finishLoad(tripId: String, miles: Double, date: String, finish: String, lastDel: Long? = null) =
        MaintenanceMileageUseCase.LoadInput(
            tripId = tripId,
            id = tripId,
            miles = miles,
            date = date,
            actualFinishDate = finish,
            lastDelMillis = lastDel,
        )

    /** Dec 10, 2026: oil change at 2:30 PM, 618-mile load finished that morning, 388-mile load tomorrow. */
    @Test
    fun screenshotCase_oilChangeToday_showsZero_notTheLoadFinishedBeforeIt() {
        val service = at("2026-12-10", 14, 30)
        val task = oilChange("2026-12-10", service)
        val loads = listOf(
            // Finished this morning, before the oil change: its miles are already in the odometer reading.
            delLoad("T-FINISHED-AM", 618.0, "2026-12-08", at("2026-12-10", 9, 15)),
            // Tomorrow's load has not been driven yet.
            delLoad("T-TOMORROW", 388.0, "2026-12-11", at("2026-12-11", 18, 0)),
        )
        val p = progress(task, loads, now = at("2026-12-10", 21, 0))
        assertEquals(0.0, p.milesDrivenSinceStart, 0.0)
        assertEquals(0, p.loadsCounted)
        assertEquals(930_293.0, p.estimatedOdometer!!, 0.0)
        assertEquals(945_293.0, p.targetOdometer!!, 0.0)
        assertEquals(15_000.0, p.milesRemaining!!, 0.0)
        assertFalse(p.isDue)
    }

    @Test
    fun screenshotCase_tomorrowsLoadCountsOnceItIsFinished() {
        val service = at("2026-12-10", 14, 30)
        val task = oilChange("2026-12-10", service)
        val loads = listOf(
            delLoad("T-FINISHED-AM", 618.0, "2026-12-08", at("2026-12-10", 9, 15)),
            delLoad("T-TOMORROW", 388.0, "2026-12-11", at("2026-12-11", 18, 0)),
        )
        val before = progress(task, loads, now = at("2026-12-11", 17, 59))
        assertEquals(0.0, before.milesDrivenSinceStart, 0.0)
        val after = progress(task, loads, now = at("2026-12-11", 18, 1))
        assertEquals(388.0, after.milesDrivenSinceStart, 0.0)
        assertEquals(1, after.loadsCounted)
        assertEquals(930_681.0, after.estimatedOdometer!!, 0.0)
        assertEquals(14_612.0, after.milesRemaining!!, 0.0)
    }

    @Test
    fun sameDayLoadFinishedAfterService_counts_beforeService_doesNot() {
        val service = at("2026-12-10", 14, 30)
        val task = oilChange("2026-12-10", service)
        val loads = listOf(
            delLoad("T-BEFORE", 100.0, "2026-12-10", at("2026-12-10", 14, 29)),
            delLoad("T-AFTER", 200.0, "2026-12-10", at("2026-12-10", 14, 31)),
        )
        val p = progress(task, loads, now = at("2026-12-10", 20, 0))
        assertEquals(200.0, p.milesDrivenSinceStart, 0.0)
        assertEquals(1, p.loadsCounted)
    }

    @Test
    fun loadStillInProgress_countsOnlyAfterItsDeliveryPasses() {
        val service = at("2026-12-10", 8, 0)
        val task = oilChange("2026-12-10", service)
        val loads = listOf(delLoad("T-ROAD", 713.0, "2026-12-09", at("2026-12-10", 23, 0)))
        assertEquals(0.0, progress(task, loads, now = at("2026-12-10", 21, 0)).milesDrivenSinceStart, 0.0)
        assertEquals(713.0, progress(task, loads, now = at("2026-12-10", 23, 30)).milesDrivenSinceStart, 0.0)
    }

    @Test
    fun loadFinishedBeforeServiceDay_neverCounts() {
        val service = at("2026-12-10", 14, 30)
        val task = oilChange("2026-12-10", service)
        val loads = listOf(
            delLoad("T-OLD", 900.0, "2026-12-07", at("2026-12-09", 22, 0)),
            finishLoad("T-OLD2", 800.0, "2026-12-07", "2026-12-09"),
        )
        assertEquals(0, progress(task, loads, now = at("2026-12-12", 9, 0)).loadsCounted)
    }

    @Test
    fun typedFinishDay_afterServiceDayCountsOnceReached_futureDayDoesNot() {
        val service = at("2026-12-10", 14, 30)
        val task = oilChange("2026-12-10", service)
        val loads = listOf(
            finishLoad("T-DAY11", 300.0, "2026-12-10", "2026-12-11"),
            finishLoad("T-DAY14", 500.0, "2026-12-12", "2026-12-14"),
        )
        val p = progress(task, loads, now = at("2026-12-12", 9, 0))
        assertEquals(300.0, p.milesDrivenSinceStart, 0.0)
        assertEquals(1, p.loadsCounted)
    }

    @Test
    fun typedFinishDay_onServiceDay_usesDeliveryTimeToOrderIt() {
        val service = at("2026-12-10", 14, 30)
        val task = oilChange("2026-12-10", service)
        val now = at("2026-12-10", 20, 0)
        val loads = listOf(
            // The finish day is the service day: only the DEL time says which side of the service it is on.
            finishLoad("T-EARLY", 100.0, "2026-12-09", "2026-12-10", at("2026-12-10", 9, 0)),
            finishLoad("T-LATE", 200.0, "2026-12-09", "2026-12-10", at("2026-12-10", 17, 0)),
            // No time known on the service day: cannot prove it was after the service, so it is left out.
            finishLoad("T-NOTIME", 400.0, "2026-12-09", "2026-12-10"),
        )
        val p = progress(task, loads, now)
        assertEquals(200.0, p.milesDrivenSinceStart, 0.0)
        assertEquals(1, p.loadsCounted)
    }

    @Test
    fun dateOnlyLoad_countsFromTheDayAfterService() {
        val service = at("2026-12-10", 14, 30)
        val task = oilChange("2026-12-10", service)
        val loads = listOf(
            MaintenanceMileageUseCase.LoadInput("T-D10", "T-D10", 100.0, "2026-12-10"),
            MaintenanceMileageUseCase.LoadInput("T-D11", "T-D11", 250.0, "2026-12-11"),
            MaintenanceMileageUseCase.LoadInput("T-D13", "T-D13", 999.0, "2026-12-13"),
        )
        val p = progress(task, loads, now = at("2026-12-12", 9, 0))
        assertEquals(250.0, p.milesDrivenSinceStart, 0.0)
    }

    @Test
    fun serviceMoment_exactTimeWhenAddedOnTheServiceDay() {
        val created = at("2026-12-10", 14, 30)
        val m = MaintenanceMileageUseCase.serviceMoment("2026-12-10", created, zone)
        assertEquals(created, m.atMillis)
        assertEquals("2026-12-10", m.dayIso)
        assertEquals(at("2026-12-11", 0, 0), m.dayEndMillis)
    }

    @Test
    fun serviceMoment_backDatedOrDateOnlyRecordFallsBackToEndOfThatDay() {
        val created = at("2026-12-10", 14, 30)
        val m = MaintenanceMileageUseCase.serviceMoment("2026-12-08", created, zone)
        assertEquals(at("2026-12-09", 0, 0) - 1L, m.atMillis)
        // A load that finished late on the back-dated day is not counted; the next day's load is.
        val task = oilChange("2026-12-08", created)
        val loads = listOf(
            delLoad("T-LATE-D8", 111.0, "2026-12-08", at("2026-12-08", 22, 0)),
            delLoad("T-D9", 222.0, "2026-12-09", at("2026-12-09", 10, 0)),
        )
        assertEquals(222.0, progress(task, loads, now = created).milesDrivenSinceStart, 0.0)
    }

    @Test
    fun serviceMoment_unparseableStartDateUsesCreatedAt() {
        val created = at("2026-12-10", 14, 30)
        assertEquals(created, MaintenanceMileageUseCase.serviceMoment("", created, zone).atMillis)
    }

    @Test
    fun calculate_sumsLongMathAndAppliesOutlierCap() {
        val service = MaintenanceMileageUseCase.serviceMoment("2026-07-24", at("2026-07-24", 8, 0), zone)
        val now = at("2026-07-28", 12, 0)
        val snap = MaintenanceMileageUseCase.calculate(
            baseOdometer = 878_030L,
            targetInterval = 20_000L,
            service = service,
            loads = listOf(
                delLoad("A", 1_500.0, "2026-07-25", at("2026-07-25", 10, 0)),
                delLoad("B", 1_778.4, "2026-07-26", at("2026-07-26", 10, 0)),
                delLoad("HUGE", 99_999.0, "2026-07-27", at("2026-07-27", 10, 0)),
                delLoad("ZERO", 0.0, "2026-07-27", at("2026-07-27", 11, 0)),
                delLoad("NEG", -50.0, "2026-07-27", at("2026-07-27", 12, 0)),
            ),
            nowMillis = now,
            zoneId = zone,
        )
        assertEquals(1_500L + 1_778L + 15_000L, snap.milesSinceService)
        assertEquals(3, snap.loadCount)
    }

    @Test
    fun calculate_dedupesSameTripId() {
        val service = MaintenanceMileageUseCase.serviceMoment("2026-07-24", at("2026-07-24", 8, 0), zone)
        val snap = MaintenanceMileageUseCase.calculate(
            0L,
            1_000L,
            service,
            listOf(
                delLoad("A", 100.0, "2026-07-25", at("2026-07-25", 10, 0)),
                delLoad("A", 100.0, "2026-07-25", at("2026-07-25", 10, 0)),
            ),
            at("2026-07-28", 12, 0),
            zone,
        )
        assertEquals(100L, snap.milesSinceService)
        assertEquals(1, snap.loadCount)
    }

    @Test
    fun urgentWhenRemainingNonPositive() {
        val task = oilChange("2026-12-01", at("2026-12-01", 8, 0)).copy(intervalMiles = 20_000.0)
        val loads = listOf(
            delLoad("T-1", 12_000.0, "2026-12-02", at("2026-12-02", 10, 0)),
            delLoad("T-2", 8_000.0, "2026-12-03", at("2026-12-03", 10, 0)),
        )
        val p = progress(task, loads, now = at("2026-12-05", 10, 0))
        assertTrue(p.isDue)
        assertEquals(0.0, p.milesRemaining!!, 0.0)
        assertEquals(1f, p.progressFraction, 0.001f)
    }
}
