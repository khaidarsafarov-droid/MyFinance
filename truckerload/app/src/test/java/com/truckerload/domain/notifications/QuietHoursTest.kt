package com.truckerload.domain.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuietHoursTest {

    private fun m(hour: Int, minute: Int = 0) = hour * 60 + minute

    @Test
    fun disabled_neverActive() {
        assertFalse(QuietHours.isActive(m(23), m(22), m(7), enabled = false))
    }

    @Test
    fun overnightWindow_activeLateAndEarly() {
        assertTrue(QuietHours.isActive(m(23), m(22), m(7), enabled = true))
        assertTrue(QuietHours.isActive(m(3), m(22), m(7), enabled = true))
        assertFalse(QuietHours.isActive(m(12), m(22), m(7), enabled = true))
        assertFalse(QuietHours.isActive(m(21), m(22), m(7), enabled = true))
    }

    @Test
    fun sameDayWindow_activeInside() {
        assertTrue(QuietHours.isActive(m(14), m(13), m(17), enabled = true))
        assertFalse(QuietHours.isActive(m(12), m(13), m(17), enabled = true))
        assertFalse(QuietHours.isActive(m(17), m(13), m(17), enabled = true))
    }

    @Test
    fun equalStartEnd_meansAlwaysQuiet() {
        assertTrue(QuietHours.isActive(0, m(8), m(8), enabled = true))
        assertTrue(QuietHours.isActive(m(15), m(8), m(8), enabled = true))
    }

    @Test
    fun justAfterMidnight_staysQuiet() {
        // GB-137 area 7 #1: 00:01–00:23 used to be read as 01:00–23:00 and broke the overnight window.
        for (minute in 0..59) {
            assertTrue("00:$minute", QuietHours.isActive(minute, m(22), m(7), enabled = true))
        }
    }

    @Test
    fun endJustAfterMidnight_isMinutesNotHours() {
        // A window 22:00–00:15 ends at 00:15, not 15:00.
        assertTrue(QuietHours.isActive(m(0, 10), m(22), 15, enabled = true))
        assertFalse(QuietHours.isActive(m(0, 20), m(22), 15, enabled = true))
        assertFalse(QuietHours.isActive(m(14), m(22), 15, enabled = true))
        assertEquals("00:15", QuietHours.label(15))
    }

    @Test
    fun storedMinutes_doNotClampToTheClockHour() {
        assertFalse(QuietHours.isActive(m(22, 10), m(22, 30), m(7), enabled = true))
        assertTrue(QuietHours.isActive(m(22, 30), m(22, 30), m(7), enabled = true))
        assertEquals("22:30", QuietHours.label(m(22, 30)))
    }

    @Test
    fun legacyStorage_hoursBecomeMinutes() {
        assertEquals(m(22), QuietHours.fromLegacyStorage(22))
        assertEquals(m(7), QuietHours.fromLegacyStorage(7))
        assertEquals(m(22, 30), QuietHours.fromLegacyStorage(m(22, 30)))
    }
}
