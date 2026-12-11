package com.truckerload.presentation.premium

import com.truckerload.R
import com.truckerload.domain.premium.PremiumOfferPrice
import com.truckerload.domain.premium.PremiumPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class PremiumOfferCopyTest {

    @Test
    fun price_usesOnlyPlayText() {
        assertNull(PremiumOfferPrice.fromPlay(null))
        assertNull(PremiumOfferPrice.fromPlay("  "))
        assertEquals("2,99 €", PremiumOfferPrice.fromPlay(" 2,99 € "))
        assertEquals(4_990_000L, PremiumPolicy.US_MONTHLY_PRICE_MICROS)
        assertEquals(49_990_000L, PremiumPolicy.US_YEARLY_PRICE_MICROS)
    }

    @Test
    fun copy_neverHardcodesTheCatalogPrice() {
        listOf("", "ru", "es", "fr").forEach { qualifier ->
            val resources = localized(qualifier)
            listOf(
                R.string.premium_body,
                R.string.premium_price_pill_no_price,
                R.string.paywall_headline_full,
                R.string.paywall_subhead_two_weeks,
                R.string.paywall_headline_short,
                R.string.paywall_legal_trial_year,
                R.string.paywall_legal_trial_month,
                R.string.paywall_short_rpm,
                R.string.paywall_short_scan,
            ).forEach { res ->
                val text = resources.getString(res)
                val hardcoded = text.contains("2.99") || text.contains("2,99") ||
                    text.contains("4.99") || text.contains("24.99") || text.contains("49.99") ||
                    text.contains("Save 30") || text.contains("30%")
                assertFalse("$qualifier: $text", hardcoded)
            }
            assertTrue(resources.getString(R.string.p0_10_paywall_pill_trial_year, "14 days", "X€").contains("X€"))
            assertTrue(resources.getString(R.string.p0_10_paywall_pill_price_month, "X€").contains("X€"))
            assertTrue(resources.getString(R.string.trial_reminder_body_no_price, "D1").contains("D1"))
        }
    }

    private fun localized(qualifier: String): android.content.res.Resources {
        val app = RuntimeEnvironment.getApplication()
        val config = android.content.res.Configuration(app.resources.configuration)
        config.setLocale(if (qualifier.isEmpty()) java.util.Locale.US else java.util.Locale.forLanguageTag(qualifier))
        return app.createConfigurationContext(config).resources
    }

    @Test
    fun paywallHeadline_isLocalizedInEveryLanguage() {
        val expected = mapOf(
            "" to "Try TruckoRig Premium free",
            "ru" to "Попробуйте TruckoRig Premium бесплатно",
            "es" to "Prueba TruckoRig Premium gratis",
            "fr" to "Essayez TruckoRig Premium gratuitement",
        )
        val short = mapOf(
            "" to "Know every dollar you keep.",
            "ru" to "Знайте каждый доллар, который остаётся вам.",
            "es" to "Conoce cada dólar que te queda.",
            "fr" to "Sachez chaque dollar qui vous reste.",
        )
        val scan = mapOf(
            "" to "Scan rate cons and BOLs and keep every document in one place.",
            "ru" to "Сканируйте Rate Con и BOL — все документы в одном месте.",
            "es" to "Escanea rate cons y BOL y guarda cada documento en un solo lugar.",
            "fr" to "Numérisez les rate cons et les BOL et gardez chaque document au même endroit.",
        )
        expected.forEach { (qualifier, headline) ->
            val resources = localized(qualifier)
            assertEquals(headline, resources.getString(R.string.paywall_headline_full))
            assertEquals(short.getValue(qualifier), resources.getString(R.string.paywall_headline_short))
            assertEquals(scan.getValue(qualifier), resources.getString(R.string.paywall_short_scan))
            val legal = resources.getString(R.string.paywall_legal_trial_year, "X")
            assertTrue(legal.contains("Google Play"))
            assertFalse(legal.contains("App Store"))
            assertTrue(legal.contains("X"))
            assertFalse(resources.getString(R.string.paywall_short_photo).contains("not "))
            assertFalse(resources.getString(R.string.paywall_short_scan).contains("not "))
        }
        assertEquals("Start 14-day free trial", localized("").getString(R.string.paywall_cta_trial, 14))
        assertEquals("Continue", localized("").getString(R.string.paywall_cta_continue))
        assertEquals("Начать пробный период на 14 дн.", localized("ru").getString(R.string.paywall_cta_trial, 14))
        assertEquals("Продолжить", localized("ru").getString(R.string.paywall_cta_continue))
        assertEquals(
            "Test it on 2 full settlement weeks.",
            localized("").getString(R.string.paywall_subhead_two_weeks),
        )
        assertEquals(
            "Проверьте на 2 полных расчётных неделях.",
            localized("ru").getString(R.string.paywall_subhead_two_weeks),
        )
    }

    @Test
    fun teaser_usesTheApprovedRussianCopy() {
        val ru = localized("ru")
        assertEquals(
            "Посчитано по вашим 9 грузам — открыть в Premium",
            ru.getQuantityString(R.plurals.premium_teaser_counted, 9, 9),
        )
        assertEquals(
            "Посчитано по вашему 1 грузу — открыть в Premium",
            ru.getQuantityString(R.plurals.premium_teaser_counted, 1, 1),
        )
    }

    @Test
    fun copy_doesNotPromisePremiumWithoutASubscription() {
        val banned = listOf("no card", "no subscription", "без карты", "без подписок", "sin tarjeta", "sans carte")
        listOf("", "ru", "es", "fr").forEach { qualifier ->
            val resources = localized(qualifier)
            val body = resources.getString(R.string.premium_body)
            val play = resources.getString(R.string.premium_play_trial)
            assertTrue("$qualifier body", body.contains("Google Play"))
            assertTrue("$qualifier play", play.contains("Google Play"))
            val combined = "$body $play".lowercase()
            banned.forEach { phrase ->
                assertFalse("$qualifier contains $phrase", combined.contains(phrase))
            }
        }
        assertTrue(localized("").getString(R.string.premium_play_trial).contains("after you subscribe"))
        assertTrue(localized("ru").getString(R.string.premium_play_trial).contains("после подписки"))
    }
}
