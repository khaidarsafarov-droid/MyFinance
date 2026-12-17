package com.truckerload.presentation.screens.add

import com.truckerload.domain.model.EquipmentType
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.StopType
import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Test

class ExistingTripMergeTest {
    @Test
    fun updateKeepsFinishDisputeAndPenaltiesAndRebindsStops() {
        val existing = load(id = "row-1", finish = "2026-06-12", dispute = true)
        val incoming = load(id = "draft", finish = null, dispute = false).copy(
            stops = listOf(
                Stop(
                    id = 1,
                    loadId = "draft",
                    stopNumber = 1,
                    type = StopType.PU,
                    puNumber = null,
                    note = null,
                    scheduledTime = "2026-06-10 08:00",
                    timezone = "America/Chicago",
                    facilityCode = null,
                    fullAddress = "Dallas, TX",
                    city = "Dallas",
                    state = "TX",
                    zip = "",
                ),
            ),
        )
        val merged = mergeExistingTripLoad(existing, incoming)
        assertEquals("row-1", merged.id)
        assertEquals("2026-06-12", merged.actualFinishDate)
        assertEquals(true, merged.isDispute)
        assertEquals("row-1", merged.stops.single().loadId)
    }

    @Test
    fun updatePreservesBookingEquipmentAndDeadheadWhenIncomingOmitsThem() {
        val existing = load(id = "row-1", finish = null, dispute = false).copy(
            broker = "TQL",
            pickupWindow = "08:00-10:00",
            deliveryWindow = "14:00-16:00",
            equipmentType = EquipmentType.REEFER,
            deadheadMiles = 45.0,
        )
        val incoming = load(id = "draft", finish = null, dispute = false)

        val merged = mergeExistingTripLoad(existing, incoming)

        assertEquals("TQL", merged.broker)
        assertEquals("08:00-10:00", merged.pickupWindow)
        assertEquals("14:00-16:00", merged.deliveryWindow)
        assertEquals(EquipmentType.REEFER, merged.equipmentType)
        assertEquals(45.0, merged.deadheadMiles, 0.01)
    }

    @Test
    fun metricFormShowsKilometersOnce() {
        assertEquals("160.9344", ManualLoadDraftMiles.forForm("100", metric = true))
        assertEquals("100", ManualLoadDraftMiles.forForm("100", metric = false))
    }

    private fun load(id: String, finish: String?, dispute: Boolean) = Load(
        id = id,
        tripId = "T-1",
        date = "2026-06-10",
        totalRate = Money.fromDollars(1000.0),
        totalMiles = 100.0,
        pointA = "Dallas, TX",
        pointB = "Austin, TX",
        puCount = 1,
        delCount = 1,
        weekNumber = 24,
        year = 2026,
        rawMessage = "",
        parsedAt = 1L,
        updatedAt = 1L,
        actualFinishDate = finish,
        isDispute = dispute,
    )
}
