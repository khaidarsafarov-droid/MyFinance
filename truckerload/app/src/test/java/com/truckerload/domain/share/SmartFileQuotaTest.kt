package com.truckerload.domain.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class SmartFileQuotaTest {

    @Test
    fun threeFreeAutoFillsThenBlockedUntilNextMonth() {
        val store = MemorySmartFileQuotaStore()
        val december = LocalDate.of(2026, 12, 21).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        val january = LocalDate.of(2027, 1, 1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        val decKey = SmartFileQuota.monthKey(december)
        val janKey = SmartFileQuota.monthKey(january)
        assertEquals("2026-12", decKey)
        assertEquals("2027-01", janKey)

        repeat(3) {
            assertTrue(SmartFileQuota.canAutoFill(store.used(decKey), premium = false))
            store.increment(decKey)
        }
        assertEquals(3, store.used(decKey))
        assertEquals(0, SmartFileQuota.remaining(store.used(decKey), premium = false))
        assertFalse(SmartFileQuota.canAutoFill(store.used(decKey), premium = false))
        assertTrue(SmartFileQuota.canAutoFill(store.used(decKey), premium = true))

        assertEquals(0, store.used(janKey))
        assertTrue(SmartFileQuota.canAutoFill(store.used(janKey), premium = false))
        assertEquals(3, SmartFileQuota.remaining(store.used(janKey), premium = false))
    }

    @Test
    fun previewDoesNotConsumeQuota() {
        val store = MemorySmartFileQuotaStore()
        val key = "2026-12"
        assertEquals(0, store.used(key))
        assertEquals(3, SmartFileQuota.remaining(store.used(key), premium = false))
    }

    @Test
    fun pendingFileLivesForTwentyFourHours() {
        val saved = 1_000_000L
        assertTrue(SmartFileQuota.pendingAlive(saved, saved + SmartFileQuota.PENDING_TTL_MS))
        assertFalse(SmartFileQuota.pendingAlive(saved, saved + SmartFileQuota.PENDING_TTL_MS + 1))
        assertFalse(SmartFileQuota.pendingAlive(0L, saved))
    }
}
