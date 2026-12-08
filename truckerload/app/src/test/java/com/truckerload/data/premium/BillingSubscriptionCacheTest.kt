package com.truckerload.data.premium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BillingSubscriptionCacheTest {
    private val now = 1_700_000_000_000L
    private val signer = HmacSha256Signer("billing-cache-test".toByteArray())

    @Test
    fun plaintextFallback_keepsSubscribedWhenTheHmacMatches() {
        val sink = MemorySink()
        val cache = SubscriptionEntitlementCache(sink, signer)
        cache.save(subscribed = true, now = now)
        cache.addPendingAck("tok-1")
        assertTrue(cache.readFresh(now))
        assertEquals(setOf("tok-1"), cache.pendingAcks())
        assertTrue(sink.record.signature.orEmpty().isNotBlank())
    }

    @Test
    fun plaintextFallback_rejectsATamperedSubscribedFlag() {
        val sink = MemorySink()
        val cache = SubscriptionEntitlementCache(sink, signer)
        cache.save(subscribed = false, now = now)
        sink.record = sink.record.copy(subscribed = true)
        assertFalse(cache.readFresh(now))
        assertTrue(cache.pendingAcks().isEmpty())
    }

    @Test
    fun plaintextFallback_rejectsATamperedPendingSet() {
        val sink = MemorySink()
        val cache = SubscriptionEntitlementCache(sink, signer)
        cache.save(subscribed = true, now = now)
        cache.addPendingAck("tok-1")
        sink.record = sink.record.copy(pendingAcks = setOf("tok-1", "forged"))
        assertFalse(cache.readFresh(now))
        assertTrue(cache.pendingAcks().isEmpty())
    }

    private class MemorySink : SubscriptionCacheSink {
        var record = SubscriptionCacheRecord.EMPTY

        override fun read(): SubscriptionCacheRecord = record

        override fun write(record: SubscriptionCacheRecord) {
            this.record = record
        }
    }
}
