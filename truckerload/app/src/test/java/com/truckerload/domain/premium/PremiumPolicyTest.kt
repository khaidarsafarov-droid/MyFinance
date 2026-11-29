package com.truckerload.domain.premium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumPolicyTest {

    @Test
    fun playSubscription_unlocksPremium() {
        val status = PremiumPolicy.status(subscribed = true)
        assertTrue(status.subscribed)
        assertTrue(status.unlocked)
        assertTrue(status.allows(PremiumFeature.TELEGRAM))
    }

    @Test
    fun inAppTrial_unlocksEverythingWithoutASubscription() {
        val status = PremiumPolicy.status(subscribed = false, trialDaysLeft = 3)
        assertTrue(status.unlocked)
        assertFalse(status.subscribed)
        assertTrue(status.allows(PremiumFeature.TELEGRAM))
        assertEquals(3, status.trialDaysLeft)
        assertEquals(0, PremiumPolicy.status(subscribed = true, trialDaysLeft = 3).trialDaysLeft)
        assertTrue(PremiumPolicy.status(subscribed = false, unlockedByLoads = true).unlocked)
        assertFalse(PremiumPolicy.status(subscribed = false, trialDaysLeft = 0).unlocked)
    }

    @Test
    fun withoutPlaySubscription_featuresStayLocked() {
        val status = PremiumPolicy.status(subscribed = false)
        assertFalse(status.unlocked)
        assertFalse(status.allows(PremiumFeature.EXPORT))
    }

    @Test
    fun offlineCache_keepsPaidDriversForAWeek() {
        val day = 24L * 60L * 60L * 1000L
        val now = 1_000L * day
        assertTrue(PremiumPolicy.cachedEntitlement(now, now - 6 * day, cachedSubscribed = true))
        assertTrue(PremiumPolicy.cachedEntitlement(now, now - 7 * day, cachedSubscribed = true))
        assertFalse(PremiumPolicy.cachedEntitlement(now, now - 7 * day - 1L, cachedSubscribed = true))
        assertTrue(PremiumPolicy.SUBSCRIPTION_CACHE_TTL_MS >= 7 * day)
    }

    @Test
    fun offlineCache_neverUnlocksWithoutAPositivePlayAnswer() {
        val now = 10_000_000_000L
        // Play said "no subscription" (expired or refunded): off at once, even if just checked.
        assertFalse(PremiumPolicy.cachedEntitlement(now, now - 1_000L, cachedSubscribed = false))
        assertFalse(PremiumPolicy.cachedEntitlement(now, 0L, cachedSubscribed = true))
        // A stamp far in the future (clock moved forward, then back) is not trusted.
        assertFalse(PremiumPolicy.cachedEntitlement(now, now + 60L * 60L * 1000L, cachedSubscribed = true))
        assertTrue(PremiumPolicy.cachedEntitlement(now, now + 60L * 1000L, cachedSubscribed = true))
    }
}
