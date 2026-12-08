package com.truckerload.presentation.screens.auth

import androidx.annotation.StringRes
import com.truckerload.R
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.domain.premium.PremiumPlan
import com.truckerload.domain.premium.PremiumPlanQuote
import com.truckerload.domain.premium.PremiumPolicy
import com.truckerload.domain.premium.TrialPeriod
import com.truckerload.domain.premium.TrialPeriodUnit

/** Which part of the first-run bot wizard is on screen. */
internal enum class TelegramOnboardingStep {
    /** Telegram import is Premium; say so before asking for a BotFather key. */
    PREMIUM,

    /** Premium is on: create the bot and paste its key. */
    TOKEN,

    /** Key saved: the chat still has to be linked with Start before loads arrive. */
    PAIR,
}

/** Play price query for the first-run Premium step. */
internal enum class TelegramPremiumLoad {
    LOADING,
    READY,
    FAILED,
}

/**
 * First-run bot wizard.
 *
 * US list prices, for iOS parity: $4.99/mo and $49.99/yr. The screen prints Play's formatted
 * price plus a period suffix (/mo, /yr, and the localized /мес, /год). A Play error or a timeout
 * shows those list prices and Retry. It does not stay on "Loading price from Google Play…".
 * Store trials are 7 days on monthly and 14 days on yearly when Play still offers them.
 */
internal object TelegramOnboardingFlow {
    /** How long the first-run step waits for Play before it offers Retry. */
    const val PLAY_PRICE_TIMEOUT_MS = 12_000L

    /** Play monthly free phase (P7D). iOS uses the same length. */
    const val MONTHLY_TRIAL_DAYS = 7

    /** Play yearly free phase (P14D). iOS uses the same length. */
    const val YEARLY_TRIAL_DAYS = 14

    fun step(premiumUnlocked: Boolean, tokenSaved: Boolean): TelegramOnboardingStep = when {
        tokenSaved -> TelegramOnboardingStep.PAIR
        !premiumUnlocked -> TelegramOnboardingStep.PREMIUM
        else -> TelegramOnboardingStep.TOKEN
    }

    /**
     * Price line under the Premium note. The free month is named only when the Play offer
     * really starts with one (a user who already used the trial gets the paid plan only).
     * Null while Play has not returned a price.
     */
    @StringRes
    fun premiumNoteRes(quote: PremiumOfferQuote?): Int? {
        if (quote == null || quote.formattedPrice.isNullOrBlank()) return null
        return if (quote.includesFreeMonth) {
            R.string.telegram_onboarding_premium_trial
        } else {
            R.string.telegram_onboarding_premium_price
        }
    }

    fun premiumLoad(quote: PremiumOfferQuote?, failed: Boolean): TelegramPremiumLoad = when {
        hasPlayPrice(quote) -> TelegramPremiumLoad.READY
        failed -> TelegramPremiumLoad.FAILED
        else -> TelegramPremiumLoad.LOADING
    }

    fun hasPlayPrice(quote: PremiumOfferQuote?): Boolean {
        val direct = !quote?.formattedPrice.isNullOrBlank()
        val planned = quote?.plans?.any { !it.formattedPrice.isNullOrBlank() } == true
        return quote != null && (direct || planned)
    }

    fun playFormattedPrice(quote: PremiumOfferQuote?, plan: PremiumPlan): String? {
        val exact = quote?.plan(plan)?.formattedPrice?.takeIf { it.isNotBlank() }
        val monthly = quote?.formattedPrice
        val monthlyFallback = monthly?.takeIf { plan == PremiumPlan.MONTHLY && it.isNotBlank() }
        return exact ?: monthlyFallback
    }

    /** Day count of Play's free phase. Null when this driver is no longer offered a trial. */
    fun trialDays(plan: PremiumPlanQuote?): Int? {
        val period = TrialPeriod.parse(plan?.freeTrialPeriod) ?: return null
        return period.count.takeIf { period.unit == TrialPeriodUnit.DAYS }
    }

    /**
     * Savings of yearly versus 12 monthly charges. Play's prices win. The US catalog
     * (about 16%) is only the offline badge, when Play has not priced the year.
     */
    fun yearlySavingsPercent(quote: PremiumOfferQuote?, showingCatalog: Boolean): Int? =
        quote?.yearlySavingsPercent ?: catalogYearlySavingsPercent().takeIf { showingCatalog }

    @StringRes
    fun priceWithPeriodRes(plan: PremiumPlan): Int = when (plan) {
        PremiumPlan.MONTHLY -> R.string.p0_01_premium_price_month
        PremiumPlan.YEARLY -> R.string.p0_01_premium_price_year
    }

    @StringRes
    fun catalogPriceRes(plan: PremiumPlan): Int = when (plan) {
        PremiumPlan.MONTHLY -> R.string.p0_01_premium_price_month_catalog
        PremiumPlan.YEARLY -> R.string.p0_01_premium_price_year_catalog
    }

    private fun catalogYearlySavingsPercent(): Int? = PremiumOfferQuote(
        formattedPrice = null,
        includesFreeMonth = false,
        plans = listOf(
            PremiumPlanQuote(
                plan = PremiumPlan.MONTHLY,
                formattedPrice = null,
                priceAmountMicros = PremiumPolicy.US_MONTHLY_PRICE_MICROS,
                priceCurrencyCode = USD,
            ),
            PremiumPlanQuote(
                plan = PremiumPlan.YEARLY,
                formattedPrice = null,
                priceAmountMicros = PremiumPolicy.US_YEARLY_PRICE_MICROS,
                priceCurrencyCode = USD,
            ),
        ),
    ).yearlySavingsPercent

    private const val USD = "USD"
}
