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
     * The United States prices to enter in Play Console live in
     * [US_MONTHLY_PRICE_MICROS] and [US_YEARLY_PRICE_MICROS]. Screens never print them.
     * Offer id: [FREE_MONTH_OFFER_ID] — legacy free-month tag [FREE_MONTH_OFFER_TAG].
     * Store trials are whatever free phase Play returns (P7D monthly, P14D yearly).
     *
     * Play localizes the charge. The button and the plan cards show only Play's price.
     */
    const val PLAY_PRODUCT_ID = "premium_monthly_subscription"

    const val PLAY_BASE_PLAN_ID = "monthly"

    /**
     * Optional yearly base plan in the same product. The app shows the yearly choice only
     * when Play returns this base plan; until it is created in Play Console nothing changes.
     */
    const val PLAY_YEARLY_BASE_PLAN_ID = "yearly"

    /** US yearly price in micros, for Play Console only. Never printed on a screen. */
    const val US_YEARLY_PRICE_MICROS = 49_990_000L

    /** Tag this offer in Play Console. A zero price alone is not enough. */
    const val FREE_MONTH_OFFER_TAG = "free-month"

    const val FREE_MONTH_OFFER_ID = "free-month"

    /**
     * US monthly price in micros, for Play Console only. Screens never print it.
     * The price text always comes from Play.
     */
    const val US_MONTHLY_PRICE_MICROS = 4_990_000L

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

/** Google Play accepted the subscription, but the payment itself is not finished yet. */
enum class PremiumPurchaseNotice { PENDING }

/** Play's formatted price, or null. Screens show neutral copy without a number when null. */
object PremiumOfferPrice {
    fun fromPlay(playFormattedPrice: String?): String? = playFormattedPrice?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * Formats [micros] in [currencyCode] for [locale]. A zero amount drops the fraction
     * ("$0") so the trial-end line can say cancel for nothing without inventing a price.
     */
    fun formatMicros(micros: Long, currencyCode: String?, locale: java.util.Locale): String? {
        val currency = currencyOrNull(currencyCode)
        if (micros < 0L || currency == null) return null
        val digits = currency.defaultFractionDigits.coerceAtLeast(0)
        val amount = java.math.BigDecimal.valueOf(micros, MICROS_SCALE)
        val format = java.text.NumberFormat.getCurrencyInstance(locale)
        format.currency = currency
        val fraction = if (micros == 0L) 0 else digits
        format.minimumFractionDigits = fraction
        format.maximumFractionDigits = fraction
        return format.format(amount)
    }

    /**
     * Yearly price divided into 12 months, rounded half-up to the currency's minor unit.
     * [fractionDigits] comes from the currency Play named, not from a hardcoded symbol.
     */
    fun perMonthMicros(yearlyMicros: Long, fractionDigits: Int): Long? {
        if (yearlyMicros <= 0L) return null
        val digits = fractionDigits.coerceIn(0, MICROS_SCALE)
        val perMonth = java.math.BigDecimal.valueOf(yearlyMicros, MICROS_SCALE)
            .divide(java.math.BigDecimal.valueOf(MONTHS_PER_YEAR), digits, java.math.RoundingMode.HALF_UP)
        return perMonth.movePointRight(MICROS_SCALE).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
    }

    fun fractionDigits(currencyCode: String?): Int? =
        currencyOrNull(currencyCode)?.defaultFractionDigits?.coerceAtLeast(0)

    private fun currencyOrNull(currencyCode: String?): java.util.Currency? {
        val code = currencyCode?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { java.util.Currency.getInstance(code.uppercase(java.util.Locale.US)) }.getOrNull()
    }

    private const val MICROS_SCALE = 6
    private const val MONTHS_PER_YEAR = 12L
}
