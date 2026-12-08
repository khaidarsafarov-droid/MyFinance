package com.truckerload.presentation.screens.detail

import com.truckerload.domain.model.StopType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
        assertEquals("08:00 CT", stopScheduleLine("08:00", "CST", "n/a"))
        assertEquals("08:00 CT", stopScheduleLine("08:00", "America/Chicago", "n/a"))
        assertEquals("08:00 ET", stopScheduleLine("08:00", "America/New_York", "n/a"))
        assertEquals("08:00", stopScheduleLine("08:00", "", "n/a"))
    }

    @Test
    fun duplicateStopCodeMatchesHeaderOnly() {
        assertTrue(isDuplicateStopCode(StopType.PU, 1, "PU1"))
        assertTrue(isDuplicateStopCode(StopType.PU, 1, "PU #1"))
        assertTrue(isDuplicateStopCode(StopType.PU, 1, "PU-1"))
        assertFalse(isDuplicateStopCode(StopType.PU, 1, "PU-48291"))
        assertFalse(isDuplicateStopCode(StopType.DEL, 2, "PU1"))
    }

    @Test
    fun cityStateBeforeZipIsADuplicate() {
        assertTrue(addressRepeatsCityLine("Dallas, TX", "Dallas, TX 75201"))
        assertTrue(addressRepeatsCityLine("Garner, NC", "Garner, NC 27529"))
        assertFalse(addressRepeatsCityLine("SWF2, Garner, NC", "Garner, NC 27529"))
    }
}
