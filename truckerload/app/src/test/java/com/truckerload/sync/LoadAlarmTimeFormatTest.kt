package com.truckerload.sync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class LoadAlarmTimeFormatTest {

    @Test
    fun hourCycleFlagChangesTheClockAndZoneIsShown() {
        val zone = ZoneId.of("America/Chicago")
        val millis = ZonedDateTime.of(2026, 1, 15, 16, 5, 0, 0, zone).toInstant().toEpochMilli()
        val twelve = LoadAlarmTimeFormat.format(millis, zone, Locale.US, is24Hour = false)
        val twentyFour = LoadAlarmTimeFormat.format(millis, zone, Locale.US, is24Hour = true)

        assertNotEquals(twelve, twentyFour)
        assertTrue(twelve, twelve.contains("PM"))
        assertTrue(twelve, twelve.contains("CST"))
        assertTrue(twentyFour, twentyFour.contains("16:05"))
        assertTrue(twentyFour, twentyFour.contains("CST"))
        assertFalse(twentyFour, twentyFour.contains("PM"))
    }

    @Test
    fun easternPickupShowsItsZone() {
        val zone = ZoneId.of("America/New_York")
        val millis = ZonedDateTime.of(2026, 7, 15, 9, 30, 0, 0, zone).toInstant().toEpochMilli()
        val label = LoadAlarmTimeFormat.format(millis, zone, Locale.US, is24Hour = false)
        assertTrue(label, label.contains("EDT") || label.contains("ET"))
    }
}
