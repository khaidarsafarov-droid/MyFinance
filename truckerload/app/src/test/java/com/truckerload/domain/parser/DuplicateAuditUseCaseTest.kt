package com.truckerload.domain.parser

import com.truckerload.domain.model.Load
import com.truckerload.domain.store.FakeDieselStore
import com.truckerload.domain.store.FakeLoadStore
import com.truckerload.domain.store.FakePaycheckStore
import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.StopType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.truckerload.domain.money.Money

class DuplicateAuditUseCaseTest {

    private val loads = FakeLoadStore()
    private val paychecks = FakePaycheckStore()
    private val diesel = FakeDieselStore()
    private val useCase = DuplicateAuditUseCase(
        loads = loads,
        paychecks = paychecks,
        diesel = diesel,
    )

    @Test
    fun `case-insensitive tripId duplicates are removed`() {
        val loads = listOf(
            sampleLoad(id = "1", tripId = "ABC123", parsedAt = 10L),
            sampleLoad(id = "2", tripId = "abc123", parsedAt = 20L),
        )

        val deleted = useCase.findDuplicateLoadIds(loads)

        assertEquals(setOf("1"), deleted)
    }

    @Test
    fun `identical stops and date are treated as duplicates`() {
        val keeper = sampleLoad(id = "1", tripId = "T-ONE", parsedAt = 10L)
        val duplicate = sampleLoad(id = "2", tripId = "T-TWO", parsedAt = 20L)

        val deleted = useCase.findDuplicateLoadIds(listOf(keeper, duplicate))

        assertEquals(setOf("1"), deleted)
    }

    @Test
    fun `different loads with same route but different rate are kept`() {
        val first = sampleLoad(id = "1", tripId = "T-ONE", parsedAt = 10L, totalRate = 1000.0)
        val second = sampleLoad(
            id = "2",
            tripId = "T-TWO",
            parsedAt = 20L,
            totalRate = 2000.0,
        )

        val deleted = useCase.findDuplicateLoadIds(listOf(first, second))

        assertTrue(deleted.isEmpty())
    }

    @Test
    fun `duplicate paycheck weeks keep the newest entry`() {
        val paychecks = listOf(
            paycheck(id = 1, addedAt = 100L),
            paycheck(id = 2, addedAt = 200L),
        )

        val deleted = useCase.findDuplicatePaycheckIds(paychecks)

        assertEquals(setOf(1), deleted)
    }

    @Test
    fun `different paychecks in the same week are preserved`() {
        val first = paycheck(id = 1, addedAt = 100L)
        val second = paycheck(id = 2, addedAt = 200L).copy(
            netAmount = Money.fromDollars(1800.0),
            rawExtractedText = "second settlement",
        )

        val deleted = useCase.findDuplicatePaycheckIds(listOf(first, second))

        assertTrue(deleted.isEmpty())
    }

    @Test
    fun `rescheduled same route date and rate is removed as duplicate`() {
        val first = sampleLoad(id = "1", tripId = "T-ONE", parsedAt = 10L)
        val rescheduled = sampleLoad(id = "2", tripId = "T-TWO", parsedAt = 20L).copy(
            stops = first.stops.map { it.copy(scheduledTime = "2026-06-10 12:00") },
        )

        val deleted = useCase.findDuplicateLoadIds(listOf(first, rescheduled))

        assertEquals(setOf("1"), deleted)
    }

    @Test
    fun `auditAndRemove after import keeps newer tripId duplicate`() = runBlocking {
        val keeper = sampleLoad(id = "1", tripId = "T-IMPORT", parsedAt = 10L)
        val dup = sampleLoad(id = "2", tripId = "t-import", parsedAt = 99L)
        loads.saved += keeper
        loads.saved += dup

        val report = useCase.auditAndRemove()

        assertEquals(2, report.scannedLoads)
        assertEquals(1, report.deletedLoads)
        assertEquals(listOf("T-IMPORT"), report.deletedLoadTripIds)
        assertEquals(listOf("1"), loads.deleted)
    }

    @Test
    fun `auditAndRemove with no duplicates returns zeros`() = runBlocking {
        loads.saved += sampleLoad(id = "1", tripId = "T-ONLY", parsedAt = 1L)

        val report = useCase.auditAndRemove()

        assertEquals(1, report.scannedLoads)
        assertEquals(0, report.deletedLoads)
        assertEquals(0, report.deletedPaychecks)
        assertEquals(0, report.deletedDiesel)
        assertTrue(report.deletedLoadTripIds.isEmpty())
    }

    private fun sampleLoad(
        id: String,
        tripId: String,
        parsedAt: Long,
        totalRate: Double = 2500.0,
    ) = Load(
        id = id,
        tripId = tripId,
        date = "2026-06-10",
        totalRate = Money.fromDollars(totalRate),
        totalMiles = 850.0,
        pointA = "Hopewell Junction, NY",
        pointB = "Garner, NC",
        puCount = 1,
        delCount = 1,
        weekNumber = 24,
        year = 2026,
        rawMessage = "Trip ID: $tripId",
        parsedAt = parsedAt,
        updatedAt = parsedAt,
        stopCount = 2,
        firstPuCityState = "Hopewell Junction, NY",
        lastDelCityState = "Garner, NC",
        stops = listOf(
            stop(1, StopType.PU, "Hopewell Junction"),
            stop(2, StopType.DEL, "Garner"),
        ),
    )

    private fun stop(number: Int, type: StopType, city: String) = Stop(
        id = number,
        loadId = "load-1",
        stopNumber = number,
        type = type,
        puNumber = null,
        note = null,
        scheduledTime = "2026-06-10 08:00",
        timezone = "America/New_York",
        facilityCode = null,
        fullAddress = "$city, ${if (type == StopType.PU) "NY" else "NC"}",
        city = city,
        state = if (type == StopType.PU) "NY" else "NC",
        zip = if (type == StopType.PU) "12533" else "27529",
    )

    @Test
    fun `manual diesel entries without raw text are not treated as duplicates`() {
        val first = diesel(id = 1, rawText = "", fillDate = "2026-06-10", gallons = 100.0)
        val second = diesel(id = 2, rawText = "", fillDate = "2026-06-10", gallons = 100.0)

        val deleted = useCase.findDuplicateDieselIds(listOf(first, second))

        assertTrue(deleted.isEmpty())
    }

    @Test
    fun `diesel receipts with different date or gallons are kept`() {
        val first = diesel(id = 1, rawText = "pilot receipt", fillDate = "2026-06-10", gallons = 100.0)
        val diffDate = diesel(id = 2, rawText = "pilot receipt", fillDate = "2026-06-11", gallons = 100.0)
        val diffGallons = diesel(id = 3, rawText = "pilot receipt", fillDate = "2026-06-10", gallons = 105.0)
        val exactDup = diesel(
            id = 4,
            rawText = "pilot receipt",
            fillDate = "2026-06-10",
            gallons = 100.0,
            addedAt = 200L,
        )

        val deleted = useCase.findDuplicateDieselIds(listOf(first, diffDate, diffGallons, exactDup))

        assertEquals(setOf(1), deleted)
    }

    private fun diesel(
        id: Int,
        rawText: String,
        fillDate: String,
        gallons: Double?,
        addedAt: Long = 100L,
    ) = com.truckerload.domain.model.Diesel(
        id = id,
        weekNumber = 24,
        year = 2026,
        weekLabel = "W24",
        weekStartDate = "2026-06-09",
        weekEndDate = "2026-06-15",
        totalAmount = Money.fromDollars(400.0),
        gallons = gallons,
        pricePerGallon = null,
        location = "Pilot",
        rawExtractedText = rawText,
        sourceFileName = null,
        addedAt = addedAt,
        fillDate = fillDate,
    )

    private fun paycheck(id: Int, addedAt: Long) =
        com.truckerload.domain.model.Paycheck(
            id = id,
            weekNumber = 24,
            year = 2026,
            weekLabel = "W24",
            weekStartDate = "2026-06-09",
            weekEndDate = "2026-06-15",
            driverName = "Test",
            grossAmount = Money.fromDollars(3000.0),
            netAmount = Money.fromDollars(2500.0),
            rawExtractedText = "settlement",
            sourceFileName = null,
            addedAt = addedAt,
        )
}
