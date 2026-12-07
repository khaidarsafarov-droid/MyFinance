package com.truckerload.domain.premium

/** One pricing phase from a Play subscription offer. */
data class PlayPricingPhase(
    val priceAmountMicros: Long,
    val billingPeriod: String,
    val billingCycleCount: Int,
    val formattedPrice: String,
    /** ISO 4217 code from Play, e.g. "USD". Empty when the phase did not carry one. */
    val priceCurrencyCode: String = "",
)

/** Offer the billing sheet can launch. Mapped from Play [ProductDetails] at the edge. */
data class PlaySubscriptionOffer(
    val offerToken: String,
    val offerId: String?,
    val basePlanId: String,
    val offerTags: Set<String>,
    val phases: List<PlayPricingPhase>,
) {
    /** First phase is a free month, and a later phase is the paid renewal. */
    val includesFreeMonth: Boolean
        get() {
            val first = phases.firstOrNull() ?: return false
            return first.priceAmountMicros == 0L &&
                first.billingPeriod == MONTH &&
                phases.any { it.priceAmountMicros > 0L }
        }

    /** First phase is free (any length Play sends: P7D, P14D, P1M...) and a paid phase follows. */
    val includesFreeTrial: Boolean
        get() {
            val first = phases.firstOrNull() ?: return false
            return first.priceAmountMicros == 0L && phases.any { it.priceAmountMicros > 0L }
        }

    /** ISO-8601 length of the free phase, e.g. "P14D" or "P1M". Null without a free trial. */
    val freeTrialPeriod: String?
        get() = phases.firstOrNull()?.billingPeriod?.takeIf { includesFreeTrial }

    /** Recurring price Play will charge after the free phase. Null if Play sent no paid phase. */
    val recurringFormattedPrice: String?
        get() = recurringPhase?.formattedPrice?.takeIf { it.isNotBlank() }

    /** Recurring price in micros (0 when unknown). */
    val recurringPriceMicros: Long
        get() = recurringPhase?.priceAmountMicros ?: 0L

    /** Currency of the recurring phase. Null when Play did not send a code. */
    val priceCurrencyCode: String?
        get() = recurringPhase?.priceCurrencyCode?.takeIf { it.isNotBlank() }

    private val recurringPhase: PlayPricingPhase?
        get() = phases.lastOrNull { it.priceAmountMicros > 0L }

    private companion object {
        const val MONTH = "P1M"
    }
}

/** Billing period the driver picks. Each one is a base plan of [PremiumPolicy.PLAY_PRODUCT_ID]. */
enum class PremiumPlan(val basePlanId: String) {
    MONTHLY(PremiumPolicy.PLAY_BASE_PLAN_ID),
    YEARLY(PremiumPolicy.PLAY_YEARLY_BASE_PLAN_ID),
}

/** One plan as Play offers it to this driver right now. Text comes from Play only. */
data class PremiumPlanQuote(
    val plan: PremiumPlan,
    val formattedPrice: String?,
    val priceAmountMicros: Long = 0L,
    val freeTrialPeriod: String? = null,
    /** ISO 4217 code from the recurring Play phase. Null when Play did not send one. */
    val priceCurrencyCode: String? = null,
)

/** What the purchase button is allowed to show. Price text always comes from Play. */
data class PremiumOfferQuote(
    val formattedPrice: String?,
    val includesFreeMonth: Boolean,
    /** Plans Play returned. Yearly is listed only when Play has that base plan. */
    val plans: List<PremiumPlanQuote> = emptyList(),
) {
    val yearly: PremiumPlanQuote? get() = plans.firstOrNull { it.plan == PremiumPlan.YEARLY }

    val monthly: PremiumPlanQuote? get() = plans.firstOrNull { it.plan == PremiumPlan.MONTHLY }

    fun plan(plan: PremiumPlan): PremiumPlanQuote? = plans.firstOrNull { it.plan == plan }

    /**
     * Whole-percent saving of the yearly plan against 12 monthly payments, both from Play
     * (same currency). Null when either price is missing or the yearly plan is not cheaper.
     */
    val yearlySavingsPercent: Int?
        get() {
            val month = monthly?.priceAmountMicros ?: return null
            val year = yearly?.priceAmountMicros ?: return null
            if (month <= 0L || year <= 0L) return null
            val full = month * MONTHS_PER_YEAR
            if (year >= full) return null
            return (((full - year) * PERCENT) / full).toInt().takeIf { it > 0 }
        }

    /**
     * Micros saved by paying yearly instead of 12 monthly charges, same currency as Play sent.
     * Null when either price is missing, the codes disagree, or the yearly plan is not cheaper.
     */
    val yearlySavingsMicros: Long?
        get() {
            val month = monthly ?: return null
            val year = yearly ?: return null
            if (!sameCurrency(month, year)) return null
            if (month.priceAmountMicros <= 0L || year.priceAmountMicros <= 0L) return null
            val saved = month.priceAmountMicros * MONTHS_PER_YEAR - year.priceAmountMicros
            return saved.takeIf { it > 0L }
        }

    private fun sameCurrency(month: PremiumPlanQuote, year: PremiumPlanQuote): Boolean {
        val monthCode = month.priceCurrencyCode?.takeIf { it.isNotBlank() }
        val yearCode = year.priceCurrencyCode?.takeIf { it.isNotBlank() }
        return monthCode == null || yearCode == null || monthCode.equals(yearCode, ignoreCase = true)
    }

    private companion object {
        const val MONTHS_PER_YEAR = 12L
        const val PERCENT = 100L
    }
}

/**
 * Picks the offer to buy.
 *
 * Eligible new subscribers get whatever free trial Play returns for the base plan. Someone who
 * already used the trial only receives the paid base plan from Play, and that plan is what we launch.
 */
object PlayOfferSelector {
    /**
     * Monthly falls back to any non-yearly offer (older catalogs). Yearly is returned only
     * when Play sent the [PremiumPolicy.PLAY_YEARLY_BASE_PLAN_ID] base plan, so the app hides
     * it until it exists in Play Console. Any free-trial offer Play returns is preferred:
     * Play only returns it to drivers who are still eligible.
     */
    fun select(offers: List<PlaySubscriptionOffer>, plan: PremiumPlan = PremiumPlan.MONTHLY): PlaySubscriptionOffer? {
        val exact = offers.filter { it.basePlanId == plan.basePlanId }
        val notYearly = offers.filter { it.basePlanId != PremiumPolicy.PLAY_YEARLY_BASE_PLAN_ID }
        val pool = when (plan) {
            PremiumPlan.MONTHLY -> exact.ifEmpty { notYearly }
            PremiumPlan.YEARLY -> exact
        }
        if (pool.isEmpty()) return null
        // Chosen by the free pricing phase, never by offer ID or tag (live: free-week, free-2-weeks).
        return pool.firstOrNull { it.includesFreeTrial }
            ?: pool.firstOrNull { it.offerId.isNullOrBlank() }
            ?: pool.first()
    }
}
