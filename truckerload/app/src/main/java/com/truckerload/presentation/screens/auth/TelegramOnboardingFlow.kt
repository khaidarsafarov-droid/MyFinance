package com.truckerload.presentation.screens.auth

import androidx.annotation.StringRes
import com.truckerload.R
import com.truckerload.domain.premium.PremiumOfferQuote

/** Which part of the first-run bot wizard is on screen. */
internal enum class TelegramOnboardingStep {
    /** Telegram import is Premium; say so before asking for a BotFather key. */
    PREMIUM,

    /** Premium is on: create the bot and paste its key. */
    TOKEN,

    /** Key saved: the chat still has to be linked with Start before loads arrive. */
    PAIR,
}

internal object TelegramOnboardingFlow {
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
}
