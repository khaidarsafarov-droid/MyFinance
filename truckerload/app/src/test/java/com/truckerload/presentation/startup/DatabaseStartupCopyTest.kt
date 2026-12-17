package com.truckerload.presentation.startup

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.truckerload.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseStartupCopyTest {

    @Test
    fun recoverableAndBlockedUseDifferentCopy() {
        assertNotEquals(databaseStartupFailedBody(true), databaseStartupFailedBody(false))
        assertEqualsRes(
            R.string.p0_01_db_startup_failed_body_recoverable,
            databaseStartupFailedBody(true),
        )
        assertEqualsRes(
            R.string.p0_01_db_startup_failed_body_blocked,
            databaseStartupFailedBody(false),
        )
    }

    @Test
    fun blockedCopyDoesNotMentionRetry() {
        listOf(Locale.ENGLISH, Locale("ru"), Locale("es"), Locale.FRENCH).forEach { locale ->
            val blocked = text(locale, databaseStartupFailedBody(false))
            val recoverable = text(locale, databaseStartupFailedBody(true))
            assertFalse(locale.toString(), mentionsRetry(blocked))
            assertTrue(locale.toString(), mentionsRetry(recoverable))
        }
    }

    private fun mentionsRetry(text: String): Boolean {
        val needles = listOf("Retry", "Try again", "Повторить", "Reintentar", "Intentar de nuevo", "Réessayer")
        return needles.any { text.contains(it, ignoreCase = true) }
    }

    private fun text(locale: Locale, res: Int): String {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config).getString(res)
    }

    private fun assertEqualsRes(expected: Int, actual: Int) {
        assertEquals(expected, actual)
    }
}
