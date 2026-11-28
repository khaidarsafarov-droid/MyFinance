package com.truckerload.domain.premium

import java.util.Locale

/** What stays behind the paid plan after the first month. The journal itself stays free. */
enum class PremiumFeature {
    TELEGRAM,
    ANALYTICS,
    WEEKLY_GOAL,
    MAP,
    TAX,
    SCANNER,
    CAMERA,
    EXPORT,
}

data class PremiumStatus(
    val subscribed: Boolean,
    val unlocked: Boolean,
) {
    fun allows(@Suppress("UNUSED_PARAMETER") feature: PremiumFeature): Boolean = unlocked

    companion object {
        val LOCKED = PremiumStatus(subscribed = false, unlocked = false)
    }
}

object PremiumPolicy {
    /**
     * Play Console subscription. The free month is a Play offer, not a timer in the app.
     *
     * Product id: [PLAY_PRODUCT_ID]
     * Base plan id: [PLAY_BASE_PLAN_ID] — auto-renewing, every month
     * United States price on that base plan: [US_MONTHLY_PRICE_MICROS] ($2.99)
     * Offer id: [FREE_MONTH_OFFER_ID] — free trial, one month, tag [FREE_MONTH_OFFER_TAG]
     *
     * Play localizes the charge. The button must show the price Play returns.
     */
    const val PLAY_PRODUCT_ID = "premium_monthly_subscription"

    const val PLAY_BASE_PLAN_ID = "monthly"

    /** Tag this offer in Play Console. A zero price alone is not enough. */
    const val FREE_MONTH_OFFER_TAG = "free-month"

    const val FREE_MONTH_OFFER_ID = "free-month"

    /** $2.99 in micros. This is the US catalog price to enter in Play Console. */
    const val US_MONTHLY_PRICE_MICROS = 2_990_000L

    /** Offline cache of a successful Play check. After this, Premium stays off until Play answers. */
    const val SUBSCRIPTION_CACHE_TTL_MS = 72L * 60L * 60L * 1000L

    /** Opening the app asks Play again only when the last answer is older than this. */
    const val FOREGROUND_REFRESH_AGE_MS = 6L * 60L * 60L * 1000L

    /** A background process start asks Play only when the last answer is older than this. */
    const val BACKGROUND_REFRESH_AGE_MS = 24L * 60L * 60L * 1000L

    /** Two refresh requests this close together (process start, then onStart) count as one. */
    const val REFRESH_ATTEMPT_DEDUPE_MS = 10L * 60L * 1000L

    /** A clock set back (check time in the future) counts as stale, so Play is asked again. */
    fun shouldRefresh(nowMs: Long, lastCheckAtMs: Long, lastAttemptAtMs: Long, minAgeMs: Long): Boolean {
        val attemptedRecently = lastAttemptAtMs > 0L && nowMs - lastAttemptAtMs in 0 until REFRESH_ATTEMPT_DEDUPE_MS
        if (attemptedRecently) return false
        return lastCheckAtMs <= 0L || nowMs < lastCheckAtMs || nowMs - lastCheckAtMs >= minAgeMs
    }

    fun subscriptionManagementUrl(packageName: String): String =
        "https://play.google.com/store/account/subscriptions?sku=$PLAY_PRODUCT_ID&package=$packageName"

    /** An active Play purchase covers both the free-trial offer and the paid month. */
    fun status(subscribed: Boolean): PremiumStatus =
        PremiumStatus(subscribed = subscribed, unlocked = subscribed)

    /**
     * Ask once, before any Play purchase. Opening the app does not start the free month.
     * Skipping leaves the free journal. Subscribing is what starts Google's trial.
     */
    fun shouldPromptForSubscription(subscribed: Boolean, offerAlreadyHandled: Boolean): Boolean =
        !subscribed && !offerAlreadyHandled

    /** US catalog price ($2.99) when Play has not returned a formatted price. */
    fun usMonthlyPriceLabel(): String {
        val dollars = US_MONTHLY_PRICE_MICROS / 1_000_000
        val cents = (US_MONTHLY_PRICE_MICROS % 1_000_000) / 10_000
        return String.format(Locale.US, "$%d.%02d", dollars, cents)
    }
}

/** Play's formatted price when it is present, otherwise the US catalog price. */
object PremiumOfferPrice {
    fun display(playFormattedPrice: String?): String {
        val fromPlay = playFormattedPrice?.trim().orEmpty()
        return fromPlay.ifEmpty { PremiumPolicy.usMonthlyPriceLabel() }
    }
}
