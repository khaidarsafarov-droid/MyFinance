package com.truckerload.sync.telegram

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.truckerload.R
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Audit G5-10 (critical #3): `/restore` in miles crashed with IllegalFormatConversionException
 * because the miles string used `%2$d` while the parser passes a Double. Miles now use `%2$.0f`
 * like the km string; this checks every app language formats a Double without throwing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RestoreManualAddedFormatTest {

    private fun localized(tag: String): Context {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val config = Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
        return base.createConfigurationContext(config)
    }

    @Test
    fun milesAndKmMessages_acceptDoubleDistance_inAllLanguages() {
        listOf("en-US", "ru-RU", "es-US", "fr-CA", "de-DE").forEach { tag ->
            val ctx = localized(tag)
            val miles = ctx.getString(R.string.sync_restore_manual_added, "T-77", 523.4, "1,850.00")
            val km = ctx.getString(R.string.sync_restore_manual_added_km, "T-77", 842.3, "1,850.00")
            assertTrue("$tag miles: $miles", miles.contains("523") && miles.contains("T-77"))
            assertTrue("$tag km: $km", km.contains("842"))
        }
    }
}
