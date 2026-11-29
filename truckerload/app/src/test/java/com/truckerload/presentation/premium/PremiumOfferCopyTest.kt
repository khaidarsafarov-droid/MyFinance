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
    fun englishHeadline_leadsWithTheFreeMonth() {
        val resources = RuntimeEnvironment.getApplication().resources
        assertEquals("First month free", resources.getString(R.string.premium_offer_title))
        assertEquals(
            "Then $2.99/month · cancel anytime",
            resources.getString(R.string.premium_offer_price_line, "$2.99"),
        )
        val body = resources.getString(R.string.premium_offer_body)
        assertTrue(body.length < 160)
        assertFalse(body.contains("Telegram, analytics"))
        assertTrue(resources.getString(R.string.premium_terms).contains("Google Play"))
        assertEquals("Try 1 month free", resources.getString(R.string.premium_subscribe))
        assertEquals(
            "Continue with the free version",
            resources.getString(R.string.premium_offer_continue_free),
        )
    }

    @Test
    @Config(qualifiers = "ru")
    fun russianHeadline_isTheFreeMonth() {
        val resources = RuntimeEnvironment.getApplication().resources
        assertEquals("Первый месяц бесплатно", resources.getString(R.string.premium_offer_title))
        assertEquals(
            "Затем 2,99 $/мес · отмена в любой момент",
            resources.getString(R.string.premium_offer_price_line, "2,99 $"),
        )
        assertTrue(resources.getString(R.string.premium_terms).contains("Google Play"))
    }

    @Test
    @Config(qualifiers = "es")
    fun spanishHeadline_isTheFreeMonth() {
        val resources = RuntimeEnvironment.getApplication().resources
        assertEquals("Primer mes gratis", resources.getString(R.string.premium_offer_title))
        assertEquals(
            "Luego 2,99 $/mes · cancela cuando quieras",
            resources.getString(R.string.premium_offer_price_line, "2,99 $"),
        )
        assertTrue(resources.getString(R.string.premium_terms).contains("Google Play"))
    }
}
