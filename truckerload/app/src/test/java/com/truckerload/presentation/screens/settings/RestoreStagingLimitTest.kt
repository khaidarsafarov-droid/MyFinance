package com.truckerload.presentation.screens.settings

import com.truckerload.data.backup.BackupArchive
import org.junit.Assert.assertEquals
import org.junit.Test

class RestoreStagingLimitTest {

    @Test
    fun plainJson_staysCappedAt32Mb() {
        assertEquals(32L * 1024 * 1024, RestoreStagingLimit.maxBytes(isZip = false, usableBytes = Long.MAX_VALUE))
    }

    @Test
    fun zipWithMedia_isNotCappedAt32Mb() {
        val free = 10L * 1024 * 1024 * 1024
        assertEquals(RestoreStagingLimit.ZIP_MAX_BYTES, RestoreStagingLimit.maxBytes(isZip = true, usableBytes = free))
    }

    @Test
    fun zip_keepsFreeSpaceReserve() {
        val free = BackupArchive.MIN_FREE_BYTES + 150L * 1024 * 1024
        assertEquals(150L * 1024 * 1024, RestoreStagingLimit.maxBytes(isZip = true, usableBytes = free))
        assertEquals(0L, RestoreStagingLimit.maxBytes(isZip = true, usableBytes = 1024L))
    }
}
