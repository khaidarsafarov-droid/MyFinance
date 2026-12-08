package com.truckerload.domain.maintenance

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MaintenanceDueTest {

    @Test
    fun milesSoon_isTheBandAboveZero_andBelowTheThreshold() {
        assertTrue(MaintenanceDue.milesSoon(isDue = false, remainingMiles = 800, intervalMiles = 15_000))
        assertTrue(MaintenanceDue.milesSoon(isDue = false, remainingMiles = 1_500, intervalMiles = 15_000))
        assertFalse(MaintenanceDue.milesSoon(isDue = true, remainingMiles = 0, intervalMiles = 15_000))
        assertFalse(MaintenanceDue.milesSoon(isDue = false, remainingMiles = 1_501, intervalMiles = 15_000))
        assertFalse(MaintenanceDue.milesSoon(isDue = false, remainingMiles = 800, intervalMiles = 0))
    }

    @Test
    fun dateSoon_isOneToSevenDays() {
        assertTrue(MaintenanceDue.dateSoon(isDue = false, daysLeft = 7))
        assertTrue(MaintenanceDue.dateSoon(isDue = false, daysLeft = 1))
        assertFalse(MaintenanceDue.dateSoon(isDue = true, daysLeft = 0))
        assertFalse(MaintenanceDue.dateSoon(isDue = false, daysLeft = 8))
        assertFalse(MaintenanceDue.dateSoon(isDue = false, daysLeft = null))
    }
}
