package com.truckerload.presentation.screens.add

import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Penalty
import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.StopType
import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AddLoadExistingTripMergeTest {

    @Test
    fun updateKeepsFinishDisputePenaltiesAndRebindsStops() {
        val existing = sample(
            id = "room-7",
            rate = 1800.0,
            miles = 400.0,
            parsedAt = 42L,
            actualFinishDate = "2026-08-21 07:05",
            isDispute = true,
            disputeResponseDate = "2026-08-25",
            disputeCompleted = true,
            disputeAmount = Money.fromDollars(120.0),
            disputeApplyToLoad = true,
            disputeAmountApplied = true,
            penalties = listOf(Penalty(3, "room-7", "Lumper", Money.fromDollars(25.0))),
            stops = listOf(stop("room-7", "Old yard")),
        )
        val incoming = sample(
            id = "T-100",
            rate = 2500.0,
            miles = 850.0,
            parsedAt = 99L,
            actualFinishDate = "2026-09-01",
            isDispute = false,
            penalties = listOf(Penalty(9, "T-100", "New fee", Money.fromDollars(10.0))),
            stops = listOf(
                stop("T-100", "Garner, NC"),
                stop("T-100", "Dallas, TX", number = 2, type = StopType.DEL),
            ),
        )

        val merged = mergeExistingTripLoad(existing, incoming)

        assertEquals("room-7", merged.id)
        assertEquals(42L, merged.parsedAt)
        assertEquals("2026-08-21 07:05", merged.actualFinishDate)
        assertTrue(merged.isDispute)
        assertEquals("2026-08-25", merged.disputeResponseDate)
        assertTrue(merged.disputeCompleted)
        assertEquals(Money.fromDollars(120.0), merged.disputeAmount)
        assertTrue(merged.disputeApplyToLoad)
        assertTrue(merged.disputeAmountApplied)
        assertEquals(existing.penalties, merged.penalties)
        assertEquals(Money.fromDollars(2500.0), merged.totalRate)
        assertEquals(850.0, merged.totalMiles, 0.01)
        assertEquals(listOf("room-7", "room-7"), merged.stops.map { it.loadId })
        assertEquals("Dallas, TX", merged.stops[1].fullAddress)
    }

    private fun stop(loadId: String, address: String, number: Int = 1, type: StopType = StopType.PU) = Stop(
        id = number,
        loadId = loadId,
        stopNumber = number,
        type = type,
        puNumber = null,
        note = null,
        scheduledTime = "",
        timezone = "",
        facilityCode = null,
        fullAddress = address,
        city = address.substringBefore(",").trim(),
        state = address.substringAfter(",", "").trim(),
        zip = "",
    )

    private fun sample(
        id: String,
        rate: Double,
        miles: Double,
        parsedAt: Long,
        actualFinishDate: String?,
        isDispute: Boolean,
        disputeResponseDate: String? = null,
        disputeCompleted: Boolean = false,
        disputeAmount: Money? = null,
        disputeApplyToLoad: Boolean = false,
        disputeAmountApplied: Boolean = false,
        penalties: List<Penalty> = emptyList(),
        stops: List<Stop> = emptyList(),
    ) = Load(
        id = id,
        tripId = "T-100",
        date = "2026-08-20",
        totalRate = Money.fromDollars(rate),
        totalMiles = miles,
        pointA = "Garner, NC",
        pointB = "Dallas, TX",
        puCount = 1,
        delCount = 1,
        weekNumber = 34,
        year = 2026,
        rawMessage = "",
        parsedAt = parsedAt,
        updatedAt = parsedAt,
        stops = stops,
        penalties = penalties,
        isDispute = isDispute,
        disputeResponseDate = disputeResponseDate,
        disputeCompleted = disputeCompleted,
        disputeAmount = disputeAmount,
        disputeApplyToLoad = disputeApplyToLoad,
        disputeAmountApplied = disputeAmountApplied,
        actualFinishDate = actualFinishDate,
    )
}
