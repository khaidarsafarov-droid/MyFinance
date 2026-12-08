package com.truckerload.domain.premium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

/**
 * Prices and timeline days are derived from Play's micros, currency, and free-phase period.
 * The sample $4.99 / $49.99 figures are what a US ProductDetails payload would carry.
 */
class PaywallPricingTest {
    private val day = 24L * 60L * 60L * 1000L
    private val monthly = PremiumPlanQuote(
        PremiumPlan.MONTHLY,
        "$4.99",
        4_990_000L,
        "P14D",
        "USD",
    )
    private val yearly = PremiumPlanQuote(
        PremiumPlan.YEARLY,
        "$49.99",
        49_990_000L,
        "P14D",
        "USD",
    )
    private val quote = PremiumOfferQuote(
        formattedPrice = "$4.99",
        includesFreeMonth = false,
        plans = listOf(monthly, yearly),
    )

    @Test
    fun savingsPercentAndDollars_comeFromPlayMicros() {
        // 12 x 4.99 = 59.88; 49.99 saves 9.89, which is 16%.
        assertEquals(16, quote.yearlySavingsPercent)
        assertEquals(9_890_000L, quote.yearlySavingsMicros)
        assertEquals("$9.89", PaywallPlanMath.savings(quote, Locale.US))
    }

    @Test
    fun perMonthEquivalent_roundsHalfUpInPlayCurrency() {
        // 49.99 / 12 = 4.16583… → $4.17.
        assertEquals(4_170_000L, PremiumOfferPrice.perMonthMicros(49_990_000L, 2))
        assertEquals("$4.17", PaywallPlanMath.perMonth(quote, Locale.US))
        assertEquals("$0", PaywallPlanMath.zero(yearly, Locale.US))
        assertEquals("$49.99", PaywallPlanMath.charged(yearly, Locale.US))
    }

    @Test
    fun chargedPrice_usesTheCurrencyCodeSoItMatchesDerivedAmounts() {
        val locale = Locale("ru", "RU")
        val card = PaywallPlanMath.charged(yearly, locale)
        val saved = PaywallPlanMath.savings(quote, locale)
        val perMonth = PaywallPlanMath.perMonth(quote, locale)
        val formatted = PremiumOfferPrice.formatMicros(yearly.priceAmountMicros, "USD", locale)
        assertEquals(formatted, card)
        assertEquals(card!!.first().isDigit(), saved!!.first().isDigit())
        assertEquals(card.first().isDigit(), perMonth!!.first().isDigit())
        if (formatted != yearly.formattedPrice) {
            assertTrue(card != yearly.formattedPrice)
        }
    }

    @Test
    fun derivedMoney_isNullWithoutACurrencyCode() {
        val bare = quote.copy(
            plans = listOf(
                monthly.copy(priceCurrencyCode = null),
                yearly.copy(priceCurrencyCode = null),
            ),
        )
        assertEquals(16, bare.yearlySavingsPercent)
        assertNull(PaywallPlanMath.perMonth(bare, Locale.US))
        assertNull(PaywallPlanMath.savings(bare, Locale.US))
        assertNull(PremiumOfferPrice.formatMicros(4_170_000L, null, Locale.US))
    }

    @Test
    fun timeline_usesTheSelectedPlansTrialLength() {
        val yearlyTimeline = PaywallTimelinePlanner.fromPeriod("P14D")
        assertEquals(PaywallTimeline(14, 12), yearlyTimeline)
        assertEquals(PaywallTimeline(7, 5), PaywallTimelinePlanner.fromPeriod("P7D"))
        assertEquals(PaywallTimeline(7, 5), PaywallTimelinePlanner.fromPeriod("P1W"))
        assertNull(PaywallTimelinePlanner.fromPeriod("P1M"))
        assertNull(PaywallTimelinePlanner.fromPeriod(null))
        assertEquals(PaywallSubhead.TWO_WEEKS, PaywallCopy.subhead(loaded = true, yearlyTimeline))
        assertEquals(PaywallSubhead.ONE_WEEK, PaywallCopy.subhead(loaded = true, PaywallTimeline(7, 5)))
        assertEquals(PaywallSubhead.PAID, PaywallCopy.subhead(loaded = true, null))
        assertEquals(PaywallSubhead.HIDDEN, PaywallCopy.subhead(loaded = false, null))
    }

    @Test
    fun ctaAndLegal_followEligibilityAndPlan() {
        assertEquals(PaywallCta.TRIAL_DAYS, PaywallCopy.cta(loaded = true, "P14D"))
        assertEquals(PaywallCta.TRIAL_DAYS, PaywallCopy.cta(loaded = true, "P7D"))
        assertEquals(PaywallCta.TRIAL_OTHER, PaywallCopy.cta(loaded = true, "P1M"))
        assertEquals(PaywallCta.CONTINUE, PaywallCopy.cta(loaded = true, null))
        assertEquals(PaywallCta.LOADING, PaywallCopy.cta(loaded = false, "P14D"))
        assertEquals(PaywallLegal.TRIAL_YEAR, PaywallCopy.legal(PremiumPlan.YEARLY, hasPrice = true, hasTrial = true))
        assertEquals(PaywallLegal.TRIAL_MONTH, PaywallCopy.legal(PremiumPlan.MONTHLY, hasPrice = true, hasTrial = true))
        assertEquals(PaywallLegal.PAID_YEAR, PaywallCopy.legal(PremiumPlan.YEARLY, hasPrice = true, hasTrial = false))
        assertEquals(PaywallLegal.NO_PRICE_TRIAL, PaywallCopy.legal(PremiumPlan.YEARLY, hasPrice = false, hasTrial = true))
        assertEquals(PaywallLegal.NO_PRICE, PaywallCopy.legal(PremiumPlan.YEARLY, hasPrice = false, hasTrial = false))
    }

    @Test
    fun storeTrialReminder_isTwoDaysBeforeThePlanStarts() {
        val start = Instant.parse("2026-06-01T00:00:00Z").toEpochMilli()
        val end14 = TrialReminderPolicy.trialEndMillis(start, "P14D", ZoneOffset.UTC)
        val end7 = TrialReminderPolicy.trialEndMillis(start, "P7D", ZoneOffset.UTC)
        assertEquals(start + 14 * day, end14)
        assertEquals(start + 7 * day, end7)
        assertEquals(2 * day, TrialReminderPolicy.REMINDER_LEAD_MS)
        assertEquals(end14 - 2 * day, end14 - TrialReminderPolicy.REMINDER_LEAD_MS)
        assertEquals(end7 - 2 * day, end7 - TrialReminderPolicy.REMINDER_LEAD_MS)
        assertEquals(12, PaywallTimelinePlanner.fromPeriod("P14D")!!.reminderDay)
        assertEquals(5, PaywallTimelinePlanner.fromPeriod("P7D")!!.reminderDay)
    }
}
