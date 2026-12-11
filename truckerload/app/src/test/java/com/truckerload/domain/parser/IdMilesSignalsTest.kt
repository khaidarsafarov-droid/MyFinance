package com.truckerload.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IdMilesSignalsTest {

    @Test
    fun michiganHighwayIsNotMiles() {
        assertNull(IdMilesSignals.miles("Route MI-59 through Dearborn"))
        val labeled = IdMilesSignals.miles("Miles: 800\nRoute MI-59")
        assertEquals(800.0, labeled!!.first, 0.001)
        assertFalse(labeled.second)
    }

    @Test
    fun loadedMilesStayPreferred() {
        val both = IdMilesSignals.miles("Loaded miles: 681\nMiles: 900")
        assertEquals(681.0, both!!.first, 0.001)
        assertTrue(both.second)
    }
}
