package com.truckerload.domain.premium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayOfferSelectorTest {

    @Test
    fun taggedFreeMonth_beatsPaidBasePlan() {
        val selected = PlayOfferSelector.select(listOf(paidMonthly(), freeMonth(tag = true)))
        assertEquals("token-free", selected?.offerToken)
        assertTrue(selected!!.includesFreeMonth)
        assertEquals("$4.99", selected.recurringFormattedPrice)
    }

    @Test
    fun offerId_selectsFreeMonthWhenTagIsMissing() {
        val selected = PlayOfferSelector.select(listOf(paidMonthly(), freeMonth(tag = false)))
        assertEquals("token-free", selected?.offerToken)
    }

    @Test
    fun untaggedFreePhase_isStillPreferred() {
        val offer = freeMonth(tag = false).copy(offerId = "trial-1")
        val selected = PlayOfferSelector.select(listOf(paidMonthly(), offer))
        assertEquals("token-free", selected?.offerToken)
    }

    @Test
    fun liveFreeWeek_isPickedByItsFreePhaseNotItsId() {
        // Both plans trial for 14 days. `free-week` is the monthly offer id; `free-month` is inactive.
        val week = PlaySubscriptionOffer(
            offerToken = "token-week",
            offerId = "free-week",
            basePlanId = PremiumPolicy.PLAY_BASE_PLAN_ID,
            offerTags = emptySet(),
            phases = listOf(PlayPricingPhase(0L, "P14D", 1, "Free"), paidPhase()),
        )
        val selected = PlayOfferSelector.select(listOf(paidMonthly(), week))
        assertEquals("token-week", selected?.offerToken)
        assertTrue(selected!!.includesFreeTrial)
        assertFalse(selected.includesFreeMonth)
    }

    @Test
    fun usedTrial_fallsBackToPaidMonthly() {
        val selected = PlayOfferSelector.select(listOf(yearly(), paidMonthly()))
        assertEquals("token-paid", selected?.offerToken)
        assertFalse(selected!!.includesFreeMonth)
        assertEquals("$4.99", selected.recurringFormattedPrice)
    }

    @Test
    fun emptyCatalog_hasNothingToBuy() {
        assertNull(PlayOfferSelector.select(emptyList()))
    }

    @Test
    fun usCatalogPrice_isThePlayConsoleTarget_neverShown() {
        assertEquals(4_990_000L, PremiumPolicy.US_MONTHLY_PRICE_MICROS)
        assertEquals(49_990_000L, PremiumPolicy.US_YEARLY_PRICE_MICROS)
        assertEquals(
            "https://play.google.com/store/account/subscriptions?sku=premium_monthly_subscription&package=com.truckorig",
            PremiumPolicy.subscriptionManagementUrl("com.truckorig"),
        )
    }

    @Test
    fun yearly_isHiddenUntilPlayReturnsTheBasePlan() {
        assertNull(PlayOfferSelector.select(listOf(paidMonthly(), freeMonth(tag = true)), PremiumPlan.YEARLY))
        val selected = PlayOfferSelector.select(listOf(paidMonthly(), yearly()), PremiumPlan.YEARLY)
        assertEquals("token-year", selected?.offerToken)
        assertEquals(PremiumPolicy.PLAY_YEARLY_BASE_PLAN_ID, selected?.basePlanId)
    }

    @Test
    fun yearly_prefersAnyTrialPlayReturns() {
        val trial = yearly().copy(
            offerToken = "token-year-trial",
            offerId = "yearly-free-month",
            phases = listOf(PlayPricingPhase(0L, "P1M", 1, "Free"), yearly().phases.single()),
        )
        val selected = PlayOfferSelector.select(listOf(yearly(), trial, paidMonthly()), PremiumPlan.YEARLY)
        assertEquals("token-year-trial", selected?.offerToken)
        assertEquals("P1M", selected?.freeTrialPeriod)
    }

    @Test
    fun monthly_neverPicksTheYearlyPlan() {
        assertNull(PlayOfferSelector.select(listOf(yearly()), PremiumPlan.MONTHLY))
    }

    @Test
    fun monthly_fourteenDayTrial_isStillATrial() {
        val twoWeeks = freeMonth(tag = false).copy(
            offerId = "trial-14",
            phases = listOf(PlayPricingPhase(0L, "P14D", 1, "Free"), paidPhase()),
        )
        val selected = PlayOfferSelector.select(listOf(paidMonthly(), twoWeeks))
        assertEquals("token-free", selected?.offerToken)
        assertTrue(selected!!.includesFreeTrial)
        assertFalse(selected.includesFreeMonth)
        assertEquals("P14D", selected.freeTrialPeriod)
    }

    @Test
    fun yearlySavings_comeFromPlayMicros() {
        val quote = PremiumOfferQuote(
            formattedPrice = "$4.99",
            includesFreeMonth = true,
            plans = listOf(
                PremiumPlanQuote(PremiumPlan.MONTHLY, "$4.99", PremiumPolicy.US_MONTHLY_PRICE_MICROS, priceCurrencyCode = "USD"),
                PremiumPlanQuote(PremiumPlan.YEARLY, "$49.99", PremiumPolicy.US_YEARLY_PRICE_MICROS, priceCurrencyCode = "USD"),
            ),
        )
        // 12 x 4.99 = 59.88; 49.99 saves 16%.
        assertEquals(16, quote.yearlySavingsPercent)
        assertEquals(9_890_000L, quote.yearlySavingsMicros)
        assertNull(quote.copy(plans = quote.plans.take(1)).yearlySavingsPercent)
        val pricier = quote.plans.map { if (it.plan == PremiumPlan.YEARLY) it.copy(priceAmountMicros = 60_000_000L) else it }
        assertNull(quote.copy(plans = pricier).yearlySavingsPercent)
    }

    @Test
    fun trialPeriod_parsesPlayIsoPeriods() {
        assertEquals(TrialPeriod(14, TrialPeriodUnit.DAYS), TrialPeriod.parse("P14D"))
        assertEquals(TrialPeriod(1, TrialPeriodUnit.MONTHS), TrialPeriod.parse("P1M"))
        assertEquals(TrialPeriod(1, TrialPeriodUnit.WEEKS), TrialPeriod.parse("p1w"))
        assertEquals(TrialPeriod(1, TrialPeriodUnit.YEARS), TrialPeriod.parse("P1Y"))
        assertNull(TrialPeriod.parse(null))
        assertNull(TrialPeriod.parse("P0D"))
        assertNull(TrialPeriod.parse("P1M2D"))
    }

    private fun paidMonthly() = PlaySubscriptionOffer(
        offerToken = "token-paid",
        offerId = null,
        basePlanId = PremiumPolicy.PLAY_BASE_PLAN_ID,
        offerTags = emptySet(),
        phases = listOf(paidPhase()),
    )

    private fun yearly() = PlaySubscriptionOffer(
        offerToken = "token-year",
        offerId = null,
        basePlanId = PremiumPolicy.PLAY_YEARLY_BASE_PLAN_ID,
        offerTags = emptySet(),
        phases = listOf(
            paidPhase().copy(
                formattedPrice = "$49.99",
                billingPeriod = "P1Y",
                priceAmountMicros = PremiumPolicy.US_YEARLY_PRICE_MICROS,
            ),
        ),
    )

    private fun freeMonth(tag: Boolean) = PlaySubscriptionOffer(
        offerToken = "token-free",
        offerId = PremiumPolicy.FREE_MONTH_OFFER_ID,
        basePlanId = PremiumPolicy.PLAY_BASE_PLAN_ID,
        offerTags = if (tag) setOf(PremiumPolicy.FREE_MONTH_OFFER_TAG) else emptySet(),
        phases = listOf(
            PlayPricingPhase(0L, "P1M", 1, "Free"),
            paidPhase(),
        ),
    )

    private fun paidPhase() = PlayPricingPhase(
        priceAmountMicros = PremiumPolicy.US_MONTHLY_PRICE_MICROS,
        billingPeriod = "P1M",
        billingCycleCount = 0,
        formattedPrice = "$4.99",
    )
}
