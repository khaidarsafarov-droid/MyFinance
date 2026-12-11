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

    @Test
    fun michiganHighwayBeforeTheMilesLineIsSkipped() {
        val labeled = IdMilesSignals.miles("Route MI-59\nMiles: 800")
        assertEquals(800.0, labeled!!.first, 0.001)
        assertFalse(labeled.second)
        assertNull(IdMilesSignals.miles("Take mi-59 east to Pontiac"))
        assertNull(IdMilesSignals.miles("Route MI - 59 through Dearborn"))
        val spaced = IdMilesSignals.miles("Route MI - 59\nMiles: 640")
        assertEquals(640.0, spaced!!.first, 0.001)
    }

    @Test
    fun plainMilesLabelsStillParse() {
        assertEquals(450.0, IdMilesSignals.miles("Miles: 450")!!.first, 0.001)
        assertEquals(450.0, IdMilesSignals.miles("Mi: 450")!!.first, 0.001)
    }
}
