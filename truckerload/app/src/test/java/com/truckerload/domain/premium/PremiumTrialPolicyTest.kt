package com.truckerload.domain.premium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumTrialPolicyTest {
    private val day = 24L * 60L * 60L * 1000L
    private val start = 1_000L * day

    @Test
    fun trial_isFourteenDaysAndCountsDown() {
        assertEquals(14, PremiumTrialPolicy.TRIAL_DAYS)
        assertEquals(14, PremiumTrialPolicy.daysLeft(start, start, start))
        assertEquals(1, PremiumTrialPolicy.daysLeft(start, start + 13 * day + 1, 0L))
        assertEquals(0, PremiumTrialPolicy.daysLeft(start, start + 14 * day, 0L))
        assertEquals(0, PremiumTrialPolicy.daysLeft(0L, start, start))
        assertEquals(1, PremiumTrialPolicy.trialDay(start, start, 0L))
        assertEquals(7, PremiumTrialPolicy.trialDay(start, start + 6 * day, 0L))
    }

    @Test
    fun clockSetBack_doesNotStretchTheTrial() {
        val highWater = start + 20 * day
        assertEquals(0, PremiumTrialPolicy.daysLeft(start, start + day, highWater))
        assertNull(PremiumTrialPolicy.msUntilChange(start, start + day, highWater))
        assertEquals(day, PremiumTrialPolicy.msUntilChange(start, start, start))
    }

    @Test
    fun reinstallOrRestore_takesTheEarliestStart() {
        assertEquals(start, PremiumTrialPolicy.earliestStart(start + 5 * day, start, null, 0L))
        assertEquals(0L, PremiumTrialPolicy.earliestStart(null, 0L))
    }

    @Test
    fun loadRule_isOffByDefault() {
        assertEquals(0, PremiumTrialPolicy.UNLOCK_UNTIL_LOAD_COUNT)
        assertEquals(false, PremiumTrialPolicy.unlockedByLoads(0))
        assertTrue(PremiumTrialPolicy.unlockedByLoads(2, limit = 3))
        assertEquals(false, PremiumTrialPolicy.unlockedByLoads(3, limit = 3))
    }

    @Test
    fun touches_followTheDaysAndEvents() {
        fun due(e: TrialEvent, trialDay: Int, left: Int, shown: Set<TrialTouch> = emptySet(), paid: Boolean = false) =
            PremiumTrialPolicy.touchDue(e, TrialState(trialDay, left, trialSeen = true, subscribed = paid), shown)

        assertNull(due(TrialEvent.LOAD_SAVED, trialDay = 6, left = 9))
        assertNull(due(TrialEvent.APP_OPEN, trialDay = 7, left = 8))
        assertNull(due(TrialEvent.ANALYTICS_OPENED, trialDay = 7, left = 8))
        assertEquals(TrialTouch.WEEK_RECAP, due(TrialEvent.LOAD_SAVED, trialDay = 7, left = 8))
        assertNull(due(TrialEvent.LOAD_SAVED, trialDay = 8, left = 7, shown = setOf(TrialTouch.WEEK_RECAP)))
        assertEquals(TrialTouch.VALUE_REPORT, due(TrialEvent.ANALYTICS_OPENED, trialDay = 12, left = 3))
        assertEquals(TrialTouch.VALUE_REPORT, due(TrialEvent.LOAD_SAVED, trialDay = 13, left = 2))
        assertNull(due(TrialEvent.APP_OPEN, trialDay = 13, left = 2))
        assertEquals(TrialTouch.TRIAL_ENDED, due(TrialEvent.APP_OPEN, trialDay = 15, left = 0))
        assertNull(due(TrialEvent.APP_OPEN, trialDay = 15, left = 0, shown = setOf(TrialTouch.TRIAL_ENDED)))
        assertNull(due(TrialEvent.APP_OPEN, trialDay = 15, left = 0, paid = true))
    }

    @Test
    fun oldInstalls_neverSeeTrialTouches() {
        val state = TrialState(trialDay = 400, daysLeft = 0, trialSeen = false, subscribed = false)
        assertNull(PremiumTrialPolicy.touchDue(TrialEvent.APP_OPEN, state, emptySet()))
    }

    @Test
    fun numbers_giveRpmAndNetAfterDiesel() {
        val n = TrialNumbers(loads = 9, grossCents = 820_000L, miles = 1_840.0, dieselCents = 120_000L)
        assertEquals(700_000L, n.netAfterDieselCents)
        assertEquals(4.456, n.avgRpm!!, 0.001)
        assertNull(TrialNumbers().avgRpm)
    }
}
