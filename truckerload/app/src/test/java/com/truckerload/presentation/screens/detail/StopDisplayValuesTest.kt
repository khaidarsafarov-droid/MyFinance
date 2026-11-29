package com.truckerload.presentation.screens.detail

import org.junit.Assert.assertEquals
import org.junit.Test

class StopDisplayValuesTest {
    @Test
    fun blankValueUsesFallback() {
        assertEquals("n/a", stopDisplayOrUnspecified(null, "n/a"))
        assertEquals("n/a", stopDisplayOrUnspecified("  ", "n/a"))
        assertEquals("DC12", stopDisplayOrUnspecified("DC12", "n/a"))
    }

    @Test
    fun cityLineSkipsEmptyParts() {
        assertEquals("n/a", stopCityLine(null, "", "  ", "n/a"))
        assertEquals("Dallas, TX 75001", stopCityLine("Dallas", "TX", "75001", "n/a"))
        assertEquals("Dallas", stopCityLine("Dallas", null, "", "n/a"))
        assertEquals("75001", stopCityLine("", "", "75001", "n/a"))
    }

    @Test
    fun scheduleLineJoinsOrFallsBack() {
        assertEquals("n/a", stopScheduleLine(" ", null, "n/a"))
        assertEquals("08:00 CST", stopScheduleLine("08:00", "CST", "n/a"))
        assertEquals("08:00", stopScheduleLine("08:00", "", "n/a"))
    }
}
