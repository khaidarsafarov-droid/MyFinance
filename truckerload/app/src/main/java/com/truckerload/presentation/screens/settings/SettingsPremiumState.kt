package com.truckerload.presentation.screens.settings

import com.truckerload.R
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.domain.premium.TrialPeriod
import java.util.Locale
import kotlin.math.roundToLong

/** What the settings hero is allowed to promise. Price text always comes from Play. */
enum class SettingsPremiumPhase {
    /** Play reports an active subscription or free-month offer. */
    ACTIVE,

    /** Play returned a free-month offer and a recurring price. */
    FREE_MONTH,

    /** Play returned only a paid price. */
    PAID,

    /** Offer is still loading. */
    UNKNOWN,

    /** Play answered (or timed out) without a price. The hero offers a retry. */
    UNAVAILABLE,
}

data class SettingsPremiumHeroModel(val phase: SettingsPremiumPhase, val price: String?, val renews: Boolean = true)

enum class SettingsPremiumMark {
    NONE,
    CROWN,
    LOCK,
}

/**
 * The six hero lines, in the order the hero draws them.
 * Every [PremiumFeature] belongs to exactly one group.
 */
enum class SettingsPremiumGroup {
    TELEGRAM,
    ANALYTICS,
    GOAL,
    MAP_AND_TAX,
    SCANNER_AND_CAMERA,
    EXPORT,
}

object SettingsPremiumState {
    fun hero(subscribed: Boolean, offerLoaded: Boolean, quote: PremiumOfferQuote?, renews: Boolean = true) = when {
        subscribed -> activeHero(renews)
        else -> inactiveHero(offerLoaded, quote, renews)
    }

    // Play Billing's on-device Purchase does not say what an existing subscriber is billed,
    // and the catalog quote is only the price for new buyers. A subscriber kept on an older
    // price (for example $2.99 after the catalog moved to $4.99) would see the wrong amount,
    // so the active hero carries no price; the real renewal price is in Google Play's
    // "Manage subscription", which the hero's Manage button opens.
    private fun activeHero(renews: Boolean): SettingsPremiumHeroModel {
        return SettingsPremiumHeroModel(SettingsPremiumPhase.ACTIVE, price = null, renews)
    }

    private fun inactiveHero(offerLoaded: Boolean, quote: PremiumOfferQuote?, renews: Boolean) = run {
        val price = if (offerLoaded) priceText(quote) else null
        val phase = when {
            price == null && offerLoaded -> SettingsPremiumPhase.UNAVAILABLE
            price == null -> SettingsPremiumPhase.UNKNOWN
            hasStoreTrial(quote) -> SettingsPremiumPhase.FREE_MONTH
            else -> SettingsPremiumPhase.PAID
        }
        SettingsPremiumHeroModel(phase, price, renews)
    }

    /** Store trial on the offer (free month flag or a Play trial period). Shared with Profile. */
    fun hasStoreTrial(quote: PremiumOfferQuote?): Boolean {
        val period = quote?.monthly?.freeTrialPeriod ?: quote?.plans?.firstOrNull()?.freeTrialPeriod
        return quote?.includesFreeMonth == true || TrialPeriod.parse(period) != null
    }

    private fun priceText(quote: PremiumOfferQuote?) = quote?.formattedPrice?.takeIf { it.isNotBlank() }

    fun renewLabelRes(renews: Boolean): Int = when {
        renews -> R.string.settings_premium_renews
        else -> R.string.settings_premium_lapses
    }

    /** Restore must stay available when Play has not priced the offer yet. */
    fun showsRestore(phase: SettingsPremiumPhase): Boolean = phase != SettingsPremiumPhase.ACTIVE

    /** The main hero button retries the Play price lookup instead of opening the paywall. */
    fun actionRetries(phase: SettingsPremiumPhase): Boolean = phase == SettingsPremiumPhase.UNAVAILABLE

    /** The main hero button is tappable in every phase except while the price is still loading. */
    fun actionEnabled(phase: SettingsPremiumPhase, purchasing: Boolean): Boolean = !purchasing && phase != PRICE_LOADING

    private val PRICE_LOADING = SettingsPremiumPhase.UNKNOWN

    fun mark(premiumRow: Boolean, unlocked: Boolean): SettingsPremiumMark = when {
        !premiumRow -> SettingsPremiumMark.NONE
        unlocked -> SettingsPremiumMark.CROWN
        else -> SettingsPremiumMark.LOCK
    }

    fun groupOf(feature: PremiumFeature): SettingsPremiumGroup = when (feature) {
        PremiumFeature.TELEGRAM -> SettingsPremiumGroup.TELEGRAM

        PremiumFeature.ANALYTICS -> SettingsPremiumGroup.ANALYTICS

        PremiumFeature.WEEKLY_GOAL -> SettingsPremiumGroup.GOAL

        PremiumFeature.MAP, PremiumFeature.TAX -> SettingsPremiumGroup.MAP_AND_TAX

        PremiumFeature.SCANNER, PremiumFeature.CAMERA, PremiumFeature.SMART_FILE_IMPORT ->
            SettingsPremiumGroup.SCANNER_AND_CAMERA

        PremiumFeature.EXPORT, PremiumFeature.EXPENSE_EXPORT -> SettingsPremiumGroup.EXPORT
    }

    /** String resource for one hero line. Declaration order of [SettingsPremiumGroup] is the grid order. */
    fun featureLabelRes(group: SettingsPremiumGroup): Int = when (group) {
        SettingsPremiumGroup.TELEGRAM -> R.string.settings_premium_feature_telegram
        SettingsPremiumGroup.ANALYTICS -> R.string.settings_premium_feature_analytics
        SettingsPremiumGroup.GOAL -> R.string.settings_premium_feature_goal
        SettingsPremiumGroup.MAP_AND_TAX -> R.string.settings_premium_feature_map_tax
        SettingsPremiumGroup.SCANNER_AND_CAMERA -> R.string.settings_premium_feature_scan
        SettingsPremiumGroup.EXPORT -> R.string.settings_premium_feature_export
    }

    fun hourLabel(hour: Int): String = com.truckerload.domain.notifications.QuietHours.label(hour)

    fun rpmAmount(value: Double): String {
        val cents = (value * 100.0).roundToLong()
        return if (cents % 100L == 0L) {
            (cents / 100L).toString()
        } else {
            String.format(Locale.US, "%.2f", cents / 100.0)
        }
    }
}
