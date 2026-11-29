package com.truckerload.domain.premium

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
    /** Days left in the in-app trial ([PremiumTrialPolicy.TRIAL_DAYS]); 0 when over or subscribed. */
    val trialDaysLeft: Int = 0,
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
     * Base plan id: [PLAY_YEARLY_BASE_PLAN_ID] — auto-renewing, every year (optional)
     * United States price on that base plan: [US_MONTHLY_PRICE_MICROS] ($2.99)
     * Offer id: [FREE_MONTH_OFFER_ID] — free trial, one month, tag [FREE_MONTH_OFFER_TAG]
     *
     * Play localizes the charge. The button must show the price Play returns.
     */
    const val PLAY_PRODUCT_ID = "premium_monthly_subscription"

    const val PLAY_BASE_PLAN_ID = "monthly"

    /**
     * Optional yearly base plan in the same product. The app shows the yearly choice only
     * when Play returns this base plan; until it is created in Play Console nothing changes.
     */
    const val PLAY_YEARLY_BASE_PLAN_ID = "yearly"

    /** $24.99 in micros: the US yearly price to enter in Play Console. Never printed. */
    const val US_YEARLY_PRICE_MICROS = 24_990_000L

    /** Tag this offer in Play Console. A zero price alone is not enough. */
    const val FREE_MONTH_OFFER_TAG = "free-month"

    const val FREE_MONTH_OFFER_ID = "free-month"

    /**
     * $2.99 in micros: the US catalog price to enter in Play Console. Documentation and
     * tests only; screens never print it. The price text always comes from Play.
     */
    const val US_MONTHLY_PRICE_MICROS = 2_990_000L

    /**
     * Offline grace for a positive Play answer. A driver without signal for days keeps
     * Premium this long. Any real Play answer (expired, refunded, canceled) replaces the
     * cached flag at once, so a short cache would only hurt paying drivers offline.
     */
    const val SUBSCRIPTION_CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L

    /** A cache stamped this far in the future (clock moved) does not unlock Premium. */
    const val CACHE_CLOCK_SKEW_MS = 5L * 60L * 1000L

    /**
     * Opening or resuming the app asks Play again when the last answer is older than this.
     * queryPurchases reads Play's local cache, so this is cheap; it catches refunds and
     * expiries within minutes of the next resume.
     */
    const val FOREGROUND_REFRESH_AGE_MS = 5L * 60L * 1000L

    /** A background process start asks Play only when the last answer is older than this. */
    const val BACKGROUND_REFRESH_AGE_MS = 24L * 60L * 60L * 1000L

    /** Two refresh requests this close together (process start, then onStart) count as one. */
    const val REFRESH_ATTEMPT_DEDUPE_MS = 60L * 1000L

    /**
     * Cached Premium while Play cannot be reached. Off when there was no answer, when the
     * last answer is older than [SUBSCRIPTION_CACHE_TTL_MS], or when its stamp is in the future.
     */
    fun cachedEntitlement(nowMs: Long, checkedAtMs: Long, cachedSubscribed: Boolean): Boolean {
        val stampTrusted = checkedAtMs > 0L && checkedAtMs - nowMs <= CACHE_CLOCK_SKEW_MS
        return cachedSubscribed && stampTrusted && nowMs - checkedAtMs <= SUBSCRIPTION_CACHE_TTL_MS
    }

    /** A clock set back (check time in the future) counts as stale, so Play is asked again. */
    fun shouldRefresh(nowMs: Long, lastCheckAtMs: Long, lastAttemptAtMs: Long, minAgeMs: Long): Boolean {
        val attemptedRecently = lastAttemptAtMs > 0L && nowMs - lastAttemptAtMs in 0 until REFRESH_ATTEMPT_DEDUPE_MS
        if (attemptedRecently) return false
        return lastCheckAtMs <= 0L || nowMs < lastCheckAtMs || nowMs - lastCheckAtMs >= minAgeMs
    }

    fun subscriptionManagementUrl(packageName: String): String =
        "https://play.google.com/store/account/subscriptions?sku=$PLAY_PRODUCT_ID&package=$packageName"

    /**
     * An active Play purchase covers both the store trial offer and the paid plan. The
     * in-app trial and the optional load rule ([PremiumTrialPolicy]) unlock too.
     */
    fun status(subscribed: Boolean, trialDaysLeft: Int = 0, unlockedByLoads: Boolean = false): PremiumStatus =
        PremiumStatus(
            subscribed = subscribed,
            unlocked = subscribed || trialDaysLeft > 0 || unlockedByLoads,
            trialDaysLeft = if (subscribed) 0 else trialDaysLeft,
        )
}

/** Play's formatted price, or null. Screens show neutral copy without a number when null. */
object PremiumOfferPrice {
    fun fromPlay(playFormattedPrice: String?): String? = playFormattedPrice?.trim()?.takeIf { it.isNotEmpty() }
}
