package com.truckerload.presentation.screens.auth

import com.truckerload.R
import com.truckerload.domain.premium.PremiumOfferQuote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TelegramOnboardingFlowTest {

    @Test
    fun lockedUserSeesPremiumStepFirst() {
        assertEquals(TelegramOnboardingStep.PREMIUM, TelegramOnboardingFlow.step(premiumUnlocked = false, tokenSaved = false))
    }

    @Test
    fun premiumUserGoesStraightToToken() {
        assertEquals(TelegramOnboardingStep.TOKEN, TelegramOnboardingFlow.step(premiumUnlocked = true, tokenSaved = false))
    }

    @Test
    fun savedTokenAlwaysLeadsToPairing() {
        assertEquals(TelegramOnboardingStep.PAIR, TelegramOnboardingFlow.step(premiumUnlocked = true, tokenSaved = true))
        assertEquals(TelegramOnboardingStep.PAIR, TelegramOnboardingFlow.step(premiumUnlocked = false, tokenSaved = true))
    }

    @Test
    fun freeMonthIsNamedOnlyWhenPlayOffersIt() {
        assertEquals(
            R.string.telegram_onboarding_premium_trial,
            TelegramOnboardingFlow.premiumNoteRes(PremiumOfferQuote("$4.99", includesFreeMonth = true)),
        )
        assertEquals(
            R.string.telegram_onboarding_premium_price,
            TelegramOnboardingFlow.premiumNoteRes(PremiumOfferQuote("$4.99", includesFreeMonth = false)),
        )
    }

    @Test
    fun noPriceMeansNoNote() {
        assertNull(TelegramOnboardingFlow.premiumNoteRes(null))
        assertNull(TelegramOnboardingFlow.premiumNoteRes(PremiumOfferQuote(null, includesFreeMonth = true)))
        assertNull(TelegramOnboardingFlow.premiumNoteRes(PremiumOfferQuote(" ", includesFreeMonth = false)))
    }
}
