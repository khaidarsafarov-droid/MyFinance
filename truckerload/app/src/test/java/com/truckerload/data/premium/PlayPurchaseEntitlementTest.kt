package com.truckerload.data.premium

import com.android.billingclient.api.Purchase
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayPurchaseEntitlementTest {

    @Test
    fun purchasedUnlocksEvenBeforeAcknowledge() {
        // An unacknowledged PURCHASED subscription (ack failed offline) still opens Premium.
        assertTrue(PlayPurchaseEntitlement.isActive(listOf(Purchase.PurchaseState.PURCHASED)))
    }

    @Test
    fun pendingOrNothingStaysLocked() {
        assertFalse(PlayPurchaseEntitlement.isActive(emptyList()))
        assertFalse(PlayPurchaseEntitlement.isActive(listOf(Purchase.PurchaseState.PENDING)))
        assertFalse(PlayPurchaseEntitlement.isActive(listOf(Purchase.PurchaseState.UNSPECIFIED_STATE)))
    }

    @Test
    fun ackRetriesBackOffAndFitInsidePlayThreeDayWindow() {
        val delays = PlayPurchaseEntitlement.ACK_RETRY_DELAYS_MS
        assertTrue(delays.isNotEmpty())
        assertTrue(delays.zipWithNext().all { (a, b) -> b > a })
        assertTrue(delays.sum() < 3L * 24 * 60 * 60 * 1000)
    }
}
