package com.truckerload.domain.ingest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Same cases as iOS `ScanDuplicateGuardTests`. */
class ScanDuplicateGuardTest {
    private val saved = listOf(
        SavedAmount("a", "2026-12-09", 43_802),
        SavedAmount("b", "2026-12-01", 43_802),
        SavedAmount("c", "2026-12-09", 12_000),
    )

    @Test
    fun sameAmountSameDayIsADuplicate() {
        assertEquals("a", ScanDuplicateGuard.find("2026-12-09", 43_802, saved)?.id)
    }

    @Test
    fun oneDayApartStillMatches() {
        assertEquals("a", ScanDuplicateGuard.find("2026-12-10", 43_802, saved)?.id)
    }

    @Test
    fun twoDaysApartOrOtherAmountIsNew() {
        assertNull(ScanDuplicateGuard.find("2026-12-11", 43_802, saved))
        assertNull(ScanDuplicateGuard.find("2026-12-09", 43_803, saved))
    }

    @Test
    fun missingDateOrAmountNeverWarns() {
        assertNull(ScanDuplicateGuard.find(null, 43_802, saved))
        assertNull(ScanDuplicateGuard.find("12/09/2026", 43_802, saved))
        assertNull(ScanDuplicateGuard.find("2026-12-09", null, saved))
        assertNull(ScanDuplicateGuard.find("2026-12-09", 0, saved))
    }

    @Test
    fun brokenSavedDateIsSkipped() {
        val rows = listOf(SavedAmount("x", "", 500), SavedAmount("y", "2026-12-09T08:00", 500))
        assertEquals("y", ScanDuplicateGuard.find("2026-12-09", 500, rows)?.id)
    }
}
