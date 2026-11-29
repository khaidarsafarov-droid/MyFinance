package com.truckerload.data.premium

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.truckerload.domain.premium.TrialTouch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PremiumTrialStoreTest {
    private val day = 24L * 60L * 60L * 1000L
    private lateinit var context: Context

    @Before
    fun clear() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("truckorig_premium_trial", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun backupOrBlockStore_onlyMovesTheStartEarlier() {
        val store = PremiumTrialStore(context)
        val now = System.currentTimeMillis()
        store.mergeEarliest(now - day)
        store.mergeEarliest(now)
        assertTrue(store.startedAt() <= now - day)
        assertEquals(13, store.daysLeft(now))
        store.mergeEarliest(now - 30 * day)
        assertEquals(0, store.daysLeft(now))
    }

    @Test
    fun trialSeen_waitsForBlockStoreAndTouchesAreRemembered() {
        val store = PremiumTrialStore(context)
        val now = System.currentTimeMillis()
        store.mergeEarliest(now)
        store.daysLeft(now, markSeen = false)
        assertFalse(store.state(now, subscribed = false).trialSeen)
        store.daysLeft(now, markSeen = true)
        assertTrue(store.state(now, subscribed = false).trialSeen)
        store.markShown(TrialTouch.WEEK_RECAP)
        assertEquals(setOf(TrialTouch.WEEK_RECAP), PremiumTrialStore(context).shownTouches())
    }

    @Test
    fun clockSetBack_keepsTheHighWaterMark() {
        val store = PremiumTrialStore(context)
        val now = System.currentTimeMillis()
        store.mergeEarliest(now)
        assertEquals(0, store.daysLeft(now + 20 * day))
        assertEquals(0, store.daysLeft(now + day))
    }
}
