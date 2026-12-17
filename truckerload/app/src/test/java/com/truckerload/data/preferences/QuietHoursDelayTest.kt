package com.truckerload.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuietHoursDelayTest {

    @Test
    fun overnightWindow_waitsUntilItEnds() {
        // 22:00–07:00 stored as minutes, now 01:00 -> six hours left.
        assertEquals(360, quietMinutesLeft(nowMinutes = 60, startStored = 1320, endStored = 420, enabled = true))
        // Just after midnight still counts as quiet (00:10).
        assertEquals(410, quietMinutesLeft(nowMinutes = 10, startStored = 1320, endStored = 420, enabled = true))
    }

    @Test
    fun minuteWindows_areRespected() {
        // 15:30–16:15 stored as minutes, now 15:45 -> 30 minutes.
        assertEquals(30, quietMinutesLeft(nowMinutes = 945, startStored = 930, endStored = 975, enabled = true))
        assertNull(quietMinutesLeft(nowMinutes = 925, startStored = 930, endStored = 975, enabled = true))
    }

    @Test
    fun offOrOutside_postsNow() {
        assertNull(quietMinutesLeft(nowMinutes = 60, startStored = 1320, endStored = 420, enabled = false))
        assertNull(quietMinutesLeft(nowMinutes = 720, startStored = 1320, endStored = 420, enabled = true))
        assertNull(quietMinutesLeft(nowMinutes = 720, startStored = 480, endStored = 480, enabled = true))
    }
}
