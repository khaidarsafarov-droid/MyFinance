package com.truckerload.domain.units

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayUnitsTest {

    @After
    fun restoreMiles() {
        DisplayUnits.install(DistanceUnit.MILES)
    }

    @Test
    fun installPublishesTheNewUnitBeforeALaterRead() {
        DisplayUnits.install(DistanceUnit.MILES)
        val before = DisplayUnits.current.value
        DisplayUnits.install(DistanceUnit.KILOMETERS)
        assertEquals(DistanceUnit.MILES, before)
        assertEquals(DistanceUnit.KILOMETERS, DisplayUnits.current.value)
        assertTrue(DisplayUnits.isMetric)
        DisplayUnits.install(DistanceUnit.MILES)
        assertEquals(DistanceUnit.MILES, DisplayUnits.current.value)
        assertFalse(DisplayUnits.isMetric)
    }
}
