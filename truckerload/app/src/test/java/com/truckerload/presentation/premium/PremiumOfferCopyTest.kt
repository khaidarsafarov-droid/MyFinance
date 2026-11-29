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
        assertEquals("Start free trial", localized("").getString(R.string.premium_subscribe))
    }

    @Test
    fun trialTouches_useTheApprovedRussianCopy() {
        val ru = localized("ru")
        assertEquals("Premium: осталось 9 дн.", ru.getQuantityString(R.plurals.premium_trial_badge, 9, 9))
        assertEquals("Понятно, работаем дальше", ru.getString(R.string.trial_touch1_ok))
        assertEquals("Оставить Premium", ru.getString(R.string.trial_touch2_keep))
        assertEquals("Напомнить позже", ru.getString(R.string.trial_touch2_later))
        assertEquals("Бесплатный тест завершён — ваши данные на месте", ru.getString(R.string.trial_touch3_title))
        assertEquals("Вернуть Premium (2,99 $/мес)", ru.getString(R.string.trial_touch3_back_price, "2,99 $"))
        assertEquals("Остаться на бесплатной версии", ru.getString(R.string.trial_touch3_stay))
        assertEquals(
            "Посчитано по вашим 9 грузам — открыть в Premium",
            ru.getQuantityString(R.plurals.premium_teaser_counted, 9, 9),
        )
        assertEquals(
            "Посчитано по вашему 1 грузу — открыть в Premium",
            ru.getQuantityString(R.plurals.premium_teaser_counted, 1, 1),
        )
        assertEquals("3 груза", ru.getQuantityString(R.plurals.trial_loads_count, 3, 3))
        // Prices only ever come from Play: no catalog number in any touch copy.
        listOf("", "ru", "es", "fr").forEach { qualifier ->
            val res = localized(qualifier)
            listOf(R.string.trial_touch2_honest, R.string.trial_touch3_more, R.string.trial_touch3_back).forEach {
                val text = res.getString(it)
                val hasCatalogPrice = text.contains("2.99") || text.contains("2,99") || text.contains("24.99")
                assertFalse("$qualifier: $text", hasCatalogPrice)
            }
        }
    }
}
