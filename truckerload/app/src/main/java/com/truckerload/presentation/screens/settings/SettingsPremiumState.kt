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

    /** Offer has not loaded, or Play sent no price. */
    UNKNOWN,
}

data class SettingsPremiumHeroModel(val phase: SettingsPremiumPhase, val price: String?)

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
    fun hero(subscribed: Boolean, offerLoaded: Boolean, quote: PremiumOfferQuote?): SettingsPremiumHeroModel {
        if (subscribed) {
            return SettingsPremiumHeroModel(SettingsPremiumPhase.ACTIVE, quote?.formattedPrice?.takeIf { it.isNotBlank() })
        }
        if (!offerLoaded) return SettingsPremiumHeroModel(SettingsPremiumPhase.UNKNOWN, null)
        val price = quote?.formattedPrice?.takeIf { it.isNotBlank() } ?: return SettingsPremiumHeroModel(
            SettingsPremiumPhase.UNKNOWN,
            null,
        )
        val trialPeriod = quote.monthly?.freeTrialPeriod ?: quote.plans.firstOrNull()?.freeTrialPeriod
        val hasTrial = quote.includesFreeMonth || TrialPeriod.parse(trialPeriod) != null
        val phase = if (hasTrial) SettingsPremiumPhase.FREE_MONTH else SettingsPremiumPhase.PAID
        return SettingsPremiumHeroModel(phase, price)
    }

    /** Restore must stay available when Play has not priced the offer yet. */
    fun showsRestore(phase: SettingsPremiumPhase): Boolean = phase != SettingsPremiumPhase.ACTIVE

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
        PremiumFeature.SCANNER, PremiumFeature.CAMERA -> SettingsPremiumGroup.SCANNER_AND_CAMERA
        PremiumFeature.EXPORT -> SettingsPremiumGroup.EXPORT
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
