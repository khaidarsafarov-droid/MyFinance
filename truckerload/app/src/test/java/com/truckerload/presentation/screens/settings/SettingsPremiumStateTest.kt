package com.truckerload.presentation.screens.settings

import com.truckerload.R
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.domain.premium.PremiumPlan
import com.truckerload.domain.premium.PremiumPlanQuote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsPremiumStateTest {
    private val freeMonth = PremiumOfferQuote(formattedPrice = "$2.99", includesFreeMonth = true)
    private val paid = PremiumOfferQuote(formattedPrice = "$4.99", includesFreeMonth = false)

    @Test
    fun hero_subscribedIgnoresWhetherTheOfferLoaded() {
        val beforeLoad = SettingsPremiumState.hero(subscribed = true, offerLoaded = false, quote = null)
        val withTrial = SettingsPremiumState.hero(subscribed = true, offerLoaded = true, quote = freeMonth)
        assertEquals(SettingsPremiumPhase.ACTIVE, beforeLoad.phase)
        assertNull(beforeLoad.price)
        assertEquals(SettingsPremiumPhase.ACTIVE, withTrial.phase)
        // Active subscribers never see the catalog price: it may differ from what they are billed.
        assertNull(withTrial.price)
    }

    @Test
    fun hero_freeMonthOnlyWhenPlayReturnedAPrice() {
        assertEquals(
            SettingsPremiumPhase.UNKNOWN,
            SettingsPremiumState.hero(subscribed = false, offerLoaded = false, quote = freeMonth).phase,
        )
        assertEquals(
            SettingsPremiumPhase.UNAVAILABLE,
            SettingsPremiumState.hero(subscribed = false, offerLoaded = true, quote = null).phase,
        )
        assertEquals(
            SettingsPremiumPhase.UNAVAILABLE,
            SettingsPremiumState.hero(
                subscribed = false,
                offerLoaded = true,
                quote = PremiumOfferQuote("  ", includesFreeMonth = true),
            ).phase,
        )
        val trial = SettingsPremiumState.hero(subscribed = false, offerLoaded = true, quote = freeMonth)
        assertEquals(SettingsPremiumPhase.FREE_MONTH, trial.phase)
        assertEquals("$2.99", trial.price)
    }

    @Test
    fun hero_activeSubscriberOnLegacyPriceDoesNotShowTheNewCatalogPrice() {
        val active = SettingsPremiumState.hero(subscribed = true, offerLoaded = true, quote = paid)
        assertEquals(SettingsPremiumPhase.ACTIVE, active.phase)
        assertNull(active.price)
    }

    @Test
    fun hero_cancelledSubscriptionDoesNotClaimItRenews() {
        val lapsed = SettingsPremiumState.hero(subscribed = true, offerLoaded = true, quote = paid, renews = false)
        val renewing = SettingsPremiumState.hero(subscribed = true, offerLoaded = true, quote = paid, renews = true)
        assertEquals(SettingsPremiumPhase.ACTIVE, lapsed.phase)
        assertFalse(lapsed.renews)
        assertEquals(true, renewing.renews)
        assertEquals(R.string.settings_premium_lapses, SettingsPremiumState.renewLabelRes(false))
        assertEquals(R.string.settings_premium_renews, SettingsPremiumState.renewLabelRes(true))
    }

    @Test
    fun restoreStaysAvailableUntilPremiumIsActive() {
        assertTrue(SettingsPremiumState.showsRestore(SettingsPremiumPhase.UNKNOWN))
        assertTrue(SettingsPremiumState.showsRestore(SettingsPremiumPhase.UNAVAILABLE))
        assertTrue(SettingsPremiumState.showsRestore(SettingsPremiumPhase.FREE_MONTH))
        assertTrue(SettingsPremiumState.showsRestore(SettingsPremiumPhase.PAID))
        assertFalse(SettingsPremiumState.showsRestore(SettingsPremiumPhase.ACTIVE))
    }

    @Test
    fun hero_priceThatNeverArrivesOffersRetryInsteadOfEndlessLoading() {
        val loading = SettingsPremiumState.hero(subscribed = false, offerLoaded = false, quote = null)
        val failed = SettingsPremiumState.hero(subscribed = false, offerLoaded = true, quote = null)
        assertEquals(SettingsPremiumPhase.UNKNOWN, loading.phase)
        assertFalse(SettingsPremiumState.actionEnabled(loading.phase, purchasing = false))
        assertFalse(SettingsPremiumState.actionRetries(loading.phase))
        assertEquals(SettingsPremiumPhase.UNAVAILABLE, failed.phase)
        assertNull(failed.price)
        assertTrue(SettingsPremiumState.actionEnabled(failed.phase, purchasing = false))
        assertTrue(SettingsPremiumState.actionRetries(failed.phase))
        assertFalse(SettingsPremiumState.actionRetries(SettingsPremiumPhase.PAID))
        assertFalse(SettingsPremiumState.actionEnabled(SettingsPremiumPhase.PAID, purchasing = true))
    }

    @Test
    fun hero_paidPlanWhenThereIsNoFreeMonth() {
        val model = SettingsPremiumState.hero(subscribed = false, offerLoaded = true, quote = paid)
        assertEquals(SettingsPremiumPhase.PAID, model.phase)
        assertEquals("$4.99", model.price)
    }

    @Test
    fun hero_fourteenDayTrialUsesTheFreeTrialPhase() {
        val trial = PremiumOfferQuote(
            formattedPrice = "$4.99",
            includesFreeMonth = false,
            plans = listOf(
                PremiumPlanQuote(
                    plan = PremiumPlan.MONTHLY,
                    formattedPrice = "$4.99",
                    freeTrialPeriod = "P14D",
                ),
            ),
        )
        val model = SettingsPremiumState.hero(subscribed = false, offerLoaded = true, quote = trial)
        assertEquals(SettingsPremiumPhase.FREE_MONTH, model.phase)
    }

    @Test
    fun mark_crownWhenUnlockedAndLockWhenNot() {
        assertEquals(SettingsPremiumMark.NONE, SettingsPremiumState.mark(premiumRow = false, unlocked = true))
        assertEquals(SettingsPremiumMark.NONE, SettingsPremiumState.mark(premiumRow = false, unlocked = false))
        assertEquals(SettingsPremiumMark.CROWN, SettingsPremiumState.mark(premiumRow = true, unlocked = true))
        assertEquals(SettingsPremiumMark.LOCK, SettingsPremiumState.mark(premiumRow = true, unlocked = false))
    }

    @Test
    fun everyPremiumFeatureMapsOntoTheHeroLines() {
        val used = PremiumFeature.entries.map { SettingsPremiumState.groupOf(it) }.toSet()
        assertEquals(SettingsPremiumGroup.entries.toSet(), used)
        val labels = SettingsPremiumGroup.entries.map { SettingsPremiumState.featureLabelRes(it) }
        assertEquals(labels.size, labels.toSet().size)
        assertEquals(R.string.settings_premium_feature_telegram, labels.first())
        assertEquals(R.string.settings_premium_feature_export, labels.last())
    }

    @Test
    fun hourLabelAndRpmAmount_keepStableDigits() {
        assertEquals("07:00", SettingsPremiumState.hourLabel(7 * 60))
        assertEquals("22:00", SettingsPremiumState.hourLabel(22 * 60))
        assertEquals("01:39", SettingsPremiumState.hourLabel(99))
        assertEquals("22:30", SettingsPremiumState.hourLabel(22 * 60 + 30))
        assertEquals("2", SettingsPremiumState.rpmAmount(2.0))
        assertEquals("2.50", SettingsPremiumState.rpmAmount(2.5))
        assertEquals("2.99", SettingsPremiumState.rpmAmount(2.99))
    }
}
