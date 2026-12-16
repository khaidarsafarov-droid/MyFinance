package com.truckerload.domain.premium

/** Which full-paywall subhead matches the selected plan's store trial. */
enum class PaywallSubhead {
    /** Offer has not loaded. Do not promise a week count yet. */
    HIDDEN,
    TWO_WEEKS,
    ONE_WEEK,
    DAYS,

    /** Loaded, and this plan has no day-counted free trial. */
    PAID,
}

enum class PaywallCta {
    LOADING,
    TRIAL_DAYS,

    /** A free phase Play sent that is not a fixed number of days (a month, a year). */
    TRIAL_OTHER,
    CONTINUE,
}

enum class PaywallLegal {
    NO_PRICE_TRIAL,
    NO_PRICE,
    TRIAL_YEAR,
    TRIAL_MONTH,
    PAID_YEAR,
    PAID_MONTH,
}

/** Pure copy selection. Strings live in resources; this only picks which one. */
object PaywallCopy {
    const val TWO_SETTLEMENT_WEEKS_DAYS = 14
    const val ONE_SETTLEMENT_WEEK_DAYS = 7

    fun subhead(loaded: Boolean, timeline: PaywallTimeline?): PaywallSubhead = when {
        !loaded -> PaywallSubhead.HIDDEN
        timeline == null -> PaywallSubhead.PAID
        timeline.trialDays == TWO_SETTLEMENT_WEEKS_DAYS -> PaywallSubhead.TWO_WEEKS
        timeline.trialDays == ONE_SETTLEMENT_WEEK_DAYS -> PaywallSubhead.ONE_WEEK
        else -> PaywallSubhead.DAYS
    }

    /** Trial headline while the offer is still loading, and whenever a day trial is on the plan. */
    // GB-137 area 6 #5: no trial promise until Play answers; loading shows the neutral "TruckoRig Premium".
    fun trialHeadline(loaded: Boolean, timeline: PaywallTimeline?): Boolean = loaded && timeline != null

    fun cta(loaded: Boolean, freeTrialPeriod: String?): PaywallCta = when {
        !loaded -> PaywallCta.LOADING
        PaywallTimelinePlanner.fromPeriod(freeTrialPeriod) != null -> PaywallCta.TRIAL_DAYS
        TrialPeriod.parse(freeTrialPeriod) != null -> PaywallCta.TRIAL_OTHER
        else -> PaywallCta.CONTINUE
    }

    fun legal(plan: PremiumPlan, hasPrice: Boolean, hasTrial: Boolean): PaywallLegal = when {
        !hasPrice && hasTrial -> PaywallLegal.NO_PRICE_TRIAL
        !hasPrice -> PaywallLegal.NO_PRICE
        hasTrial && plan == PremiumPlan.YEARLY -> PaywallLegal.TRIAL_YEAR
        hasTrial -> PaywallLegal.TRIAL_MONTH
        plan == PremiumPlan.YEARLY -> PaywallLegal.PAID_YEAR
        else -> PaywallLegal.PAID_MONTH
    }

    /** The plan the button will actually buy. Yearly only when Play returned it. */
    fun effectivePlan(selected: PremiumPlan, quote: PremiumOfferQuote?): PremiumPlan = when {
        quote == null -> selected
        quote.plan(selected) != null -> selected
        quote.monthly != null -> PremiumPlan.MONTHLY
        quote.yearly != null -> PremiumPlan.YEARLY
        else -> selected
    }
}
