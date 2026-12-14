package com.truckerload.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class AutoBackupStatusTest {

    @Test
    fun offWinsOverAnyExistingCopy() {
        assertEquals(AutoBackupStatus.Off, AutoBackupStatus.resolve(enabled = false, lookedUp = true, newestMillis = 1_000L))
        assertEquals(AutoBackupStatus.Off, AutoBackupStatus.resolve(enabled = false, lookedUp = false, newestMillis = null))
    }

    @Test
    fun onWhileTheNewestCopyIsStillBeingRead() {
        assertEquals(AutoBackupStatus.On, AutoBackupStatus.resolve(enabled = true, lookedUp = false, newestMillis = null))
    }

    @Test
    fun noCopyYetWhenNothingWasSaved() {
        assertEquals(AutoBackupStatus.NoCopyYet, AutoBackupStatus.resolve(enabled = true, lookedUp = true, newestMillis = null))
        assertEquals(AutoBackupStatus.NoCopyYet, AutoBackupStatus.resolve(enabled = true, lookedUp = true, newestMillis = 0L))
    }

    @Test
    fun lastCopyCarriesTheFileTime() {
        val millis = 1_765_000_000_000L
        assertEquals(
            AutoBackupStatus.LastCopy(millis),
            AutoBackupStatus.resolve(enabled = true, lookedUp = true, newestMillis = millis),
        )
    }

    @Test
    fun formatTimeIncludesTheYear() {
        val text = AutoBackupStatus.formatTime(1_765_000_000_000L, Locale.US)
        assertTrue(text, text.contains("2025"))
    }
}
