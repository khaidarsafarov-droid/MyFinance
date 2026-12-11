package com.truckerload.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class MediaNamesTest {
    @Test
    fun bareNameMatchesTheSharedPattern() {
        val name = MediaNames.bare("rcpt", "JPG", LocalDateTime.of(2026, 12, 11, 9, 5, 7))
        assertTrue(name, name.startsWith("rcpt_20261211_090507_"))
        assertTrue(name.endsWith(".jpg"))
        assertTrue(MediaNames.isBare(name))
    }

    @Test
    fun blankExtensionFallsBackToBin() {
        assertTrue(MediaNames.bare("doc", "").endsWith(".bin"))
    }

    @Test
    fun rejectsFoldersSpacesAndUnknownPrefixes() {
        assertFalse(MediaNames.isBare("misc/rcpt_20261211_090507_abcdef.jpg"))
        assertFalse(MediaNames.isBare("diesel_scan.jpg"))
        assertFalse(MediaNames.isBare("pic_20261211_090507_abcdef.jpg"))
        assertEquals(true, MediaNames.isBare("scan_20261211_090507_0a1b2c.pdf"))
    }

    @Test
    fun photoTimestampsUseUsFormat() {
        assertEquals("MM/dd/yyyy h:mm a", PhotoManager.DATE_TIME_PATTERN)
    }
}
