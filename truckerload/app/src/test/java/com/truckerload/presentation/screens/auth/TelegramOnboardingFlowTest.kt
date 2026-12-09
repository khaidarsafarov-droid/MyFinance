package com.truckerload.presentation.screens.auth

import com.truckerload.R
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.domain.premium.PremiumPlan
import com.truckerload.domain.premium.PremiumPlanQuote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    fun playTrialLengthsAndCatalogSavingsMatchTheStoreOffer() {
        val monthly = PremiumPlanQuote(PremiumPlan.MONTHLY, "$4.99", freeTrialPeriod = "P7D")
        val yearly = PremiumPlanQuote(PremiumPlan.YEARLY, "$49.99", freeTrialPeriod = "P14D")
        assertEquals(TelegramOnboardingFlow.MONTHLY_TRIAL_DAYS, TelegramOnboardingFlow.trialDays(monthly))
        assertEquals(TelegramOnboardingFlow.YEARLY_TRIAL_DAYS, TelegramOnboardingFlow.trialDays(yearly))
        assertEquals(16, TelegramOnboardingFlow.yearlySavingsPercent(null, showingCatalog = true))
        assertNull(TelegramOnboardingFlow.yearlySavingsPercent(null, showingCatalog = false))
        assertEquals(TelegramPremiumLoad.FAILED, TelegramOnboardingFlow.premiumLoad(null, failed = true))
        assertEquals(TelegramPremiumLoad.LOADING, TelegramOnboardingFlow.premiumLoad(null, failed = false))
    }

    @Test
    fun planCardsDoNotPrintACatalogPrice() {
        val source = java.io.File("src/main/java/com/truckerload/presentation/screens/auth/TelegramOnboardingPremiumStep.kt")
            .takeIf { it.isFile }
            ?.readText()
            ?: java.io.File("app/src/main/java/com/truckerload/presentation/screens/auth/TelegramOnboardingPremiumStep.kt").readText()
        assertTrue(source.contains("R.string.premium_price_loading"))
        assertFalse(source.contains("catalogPriceRes"))
        assertFalse(source.contains("p0_01_premium_price_month_catalog"))
    }

    @Test
    fun noPriceMeansNoNote() {
        assertNull(TelegramOnboardingFlow.premiumNoteRes(null))
        assertNull(TelegramOnboardingFlow.premiumNoteRes(PremiumOfferQuote(null, includesFreeMonth = true)))
        assertNull(TelegramOnboardingFlow.premiumNoteRes(PremiumOfferQuote(" ", includesFreeMonth = false)))
    }
}
