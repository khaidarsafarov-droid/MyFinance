package com.truckerload.domain.premium

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaywallTrialHeadlineTest {

    @Test
    fun whilePlayLoads_noTrialPromise() {
        assertFalse(PaywallCopy.trialHeadline(loaded = false, timeline = null))
    }

    @Test
    fun loadedWithTrial_promisesTrial() {
        assertTrue(PaywallCopy.trialHeadline(loaded = true, timeline = PaywallTimeline(trialDays = 14, reminderDay = 12)))
    }

    @Test
    fun loadedWithoutTrial_paidHeadline() {
        assertFalse(PaywallCopy.trialHeadline(loaded = true, timeline = null))
    }
}
