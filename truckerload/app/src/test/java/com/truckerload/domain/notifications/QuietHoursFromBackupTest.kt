package com.truckerload.domain.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuietHoursFromBackupTest {

    @Test
    fun exactMinutesWinSoEarlyMinutesAreNotReadAsHours() {
        // 00:01–00:23 must not turn into 01:00–23:00 after restore.
        assertEquals(1, QuietHours.fromBackup(exactMinutes = 1, legacyValue = 1))
        assertEquals(23, QuietHours.fromBackup(exactMinutes = 23, legacyValue = 23))
        assertEquals(0, QuietHours.fromBackup(exactMinutes = 0, legacyValue = 0))
    }

    @Test
    fun legacyFilesKeepTheHourHeuristic() {
        assertEquals(22 * 60, QuietHours.fromBackup(exactMinutes = null, legacyValue = 22))
        assertEquals(1350, QuietHours.fromBackup(exactMinutes = null, legacyValue = 1350))
    }

    @Test
    fun outOfRangeIsClampedAndMissingIsNull() {
        assertEquals(1439, QuietHours.fromBackup(exactMinutes = 5000, legacyValue = null))
        assertNull(QuietHours.fromBackup(exactMinutes = null, legacyValue = null))
    }
}
