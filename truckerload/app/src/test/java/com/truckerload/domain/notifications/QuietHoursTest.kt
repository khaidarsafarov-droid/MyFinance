package com.truckerload.domain.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuietHoursTest {

    @Test
    fun disabled_neverActive() {
        assertFalse(QuietHours.isActive(23, 22, 7, enabled = false))
    }

    @Test
    fun overnightWindow_activeLateAndEarly() {
        assertTrue(QuietHours.isActive(23, 22, 7, enabled = true))
        assertTrue(QuietHours.isActive(3, 22, 7, enabled = true))
        assertFalse(QuietHours.isActive(12, 22, 7, enabled = true))
        assertFalse(QuietHours.isActive(21, 22, 7, enabled = true))
    }

    @Test
    fun sameDayWindow_activeInside() {
        assertTrue(QuietHours.isActive(14, 13, 17, enabled = true))
        assertFalse(QuietHours.isActive(12, 13, 17, enabled = true))
        assertFalse(QuietHours.isActive(17, 13, 17, enabled = true))
    }

    @Test
    fun equalStartEnd_meansAlwaysQuiet() {
        assertTrue(QuietHours.isActive(0, 8, 8, enabled = true))
        assertTrue(QuietHours.isActive(15, 8, 8, enabled = true))
    }

    @Test
    fun storedMinutes_doNotClampToTheClockHour() {
        // 22:30 = 1350. 22:10 is 1330, still before the window.
        assertFalse(QuietHours.isActive(22 * 60 + 10, 22 * 60 + 30, 7 * 60, enabled = true))
        assertTrue(QuietHours.isActive(22 * 60 + 30, 22 * 60 + 30, 7 * 60, enabled = true))
        assertEquals("22:30", QuietHours.label(22 * 60 + 30))
        assertEquals("22:00", QuietHours.label(22))
    }
}
