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
        assertEquals(2_990_000L, PremiumPolicy.US_MONTHLY_PRICE_MICROS)
    }

    @Test
    fun copy_neverHardcodesTheCatalogPrice() {
        listOf("", "ru", "es", "fr").forEach { qualifier ->
            val resources = localized(qualifier)
            listOf(
                R.string.premium_body,
                R.string.premium_price_pill_no_price,
                R.string.premium_offer_price_line_no_price,
                R.string.paywall_subheadline,
            ).forEach { res ->
                val text = resources.getString(res)
                assertFalse("$qualifier: $text", text.contains("2.99") || text.contains("2,99"))
            }
            assertTrue(resources.getString(R.string.premium_price_pill, "X€").contains("X€"))
            assertTrue(resources.getString(R.string.premium_price_pill_paid, "X€").contains("X€"))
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
            "" to "Pays for itself on one broker call",
            "ru" to "Окупается за один звонок брокеру",
            "es" to "Se paga solo con una llamada al bróker",
            "fr" to "Rentabilisé dès un appel au courtier",
        )
        expected.forEach { (qualifier, headline) ->
            val resources = localized(qualifier)
            assertEquals(headline, resources.getString(R.string.paywall_headline_default))
            assertTrue(resources.getString(R.string.premium_terms).contains("Google Play"))
        }
        assertEquals("Try 1 month free", localized("").getString(R.string.premium_subscribe))
    }
}
