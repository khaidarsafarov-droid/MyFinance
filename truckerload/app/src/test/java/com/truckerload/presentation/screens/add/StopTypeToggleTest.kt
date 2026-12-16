package com.truckerload.presentation.screens.add

import com.truckerload.domain.model.StopType
import com.truckerload.domain.parser.ManualLoadFactory
import org.junit.Assert.assertEquals
import org.junit.Test

class StopTypeToggleTest {
    @Test
    fun defaultsToFirstPickupThenDeliveries() {
        val fields = ManualLoadFields(pointA = "Dallas, TX", pointB = "Waco, TX", extraPoints = listOf("Austin, TX"))

        assertEquals(listOf(StopType.PU, StopType.DEL, StopType.DEL), fields.filledPointTypes())
    }

    @Test
    fun twoPickupsOneDeliveryAreSaved() {
        val fields = ManualLoadFields(pointA = "Dallas, TX", pointB = "Waco, TX", extraPoints = listOf("Austin, TX"))
            .toggleType(1)
        val built = ManualLoadFactory.build(
            tripId = "T1",
            date = "2026-12-01",
            rate = 1000.0,
            miles = 300.0,
            pointA = fields.pointA,
            pointB = fields.pointB,
            extraPoints = fields.extraPoints,
        )
        val load = built.withStopTypes(fields.filledPointTypes())

        assertEquals(listOf(StopType.PU, StopType.PU, StopType.DEL), load.stops.map { it.type })
        assertEquals(2, load.puCount)
        assertEquals(1, load.delCount)
    }

    @Test
    fun removingAPointShiftsLaterPickups() {
        val fields = ManualLoadFields(pointA = "A", pointB = "B", extraPoints = listOf("C", "D"))
            .toggleType(3)
            .removePoint(2)

        assertEquals(setOf(0, 2), fields.pickupPoints)
    }

    @Test
    fun blankPointsAreSkipped() {
        val fields = ManualLoadFields(pointA = "A", pointB = "", extraPoints = listOf("C")).toggleType(2)

        assertEquals(listOf(StopType.PU, StopType.PU), fields.filledPointTypes())
    }
}
