package com.truckerload.sync.telegram

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.truckerload.presentation.screens.settings.TelegramBotState
import com.truckerload.presentation.screens.settings.TelegramBotStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelegramTokenHealthTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun rejectedTokenIsRememberedUntilANewTokenIsSaved() {
        TelegramTokenHealth.install(context)
        TelegramTokenHealth.clear(context)
        assertFalse(TelegramTokenHealth.isRejected(context, "111:old"))
        TelegramTokenHealth.reportUnauthorized("111:old")
        assertTrue(TelegramTokenHealth.isRejected(context, "111:old"))
        // A different (new) token is not rejected.
        assertFalse(TelegramTokenHealth.isRejected(context, "222:new"))
        TelegramTokenHealth.clear(context)
        assertFalse(TelegramTokenHealth.isRejected(context, "111:old"))
    }

    @Test
    fun blankTokenIsNeverRejected() {
        TelegramTokenHealth.reportUnauthorized("111:old")
        assertFalse(TelegramTokenHealth.isRejected(context, ""))
        assertFalse(TelegramTokenHealth.isRejected(context, null))
        TelegramTokenHealth.clear(context)
    }

    @Test
    fun fingerprintDoesNotContainTheToken() {
        val fp = TelegramTokenHealth.fingerprint("111:secret")
        assertEquals(64, fp.length)
        assertFalse(fp.contains("secret"))
    }

    @Test
    fun rejectedKeyNeverShowsConnected() {
        assertEquals(
            TelegramBotState.KEY_REJECTED,
            TelegramBotStatus.resolve(premium = true, hasToken = true, chatLinked = true, online = true, keyRejected = true),
        )
        assertEquals(
            TelegramBotState.ONLINE,
            TelegramBotStatus.resolve(premium = true, hasToken = true, chatLinked = true, online = true, keyRejected = false),
        )
        assertEquals(
            TelegramBotState.NOT_CONNECTED,
            TelegramBotStatus.resolve(premium = true, hasToken = false, chatLinked = true, online = true, keyRejected = true),
        )
    }
}
