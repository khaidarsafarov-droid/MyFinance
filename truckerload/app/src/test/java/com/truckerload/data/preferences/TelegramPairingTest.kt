package com.truckerload.data.preferences

import android.content.Context
import android.database.sqlite.SQLiteException
import com.truckerload.data.local.KeystoreLockedException
import com.truckerload.sync.telegram.PoisonDecision
import com.truckerload.sync.telegram.TelegramPairHint
import com.truckerload.sync.telegram.bareStartWindowOpen
import com.truckerload.sync.telegram.isInfrastructureFailure
import com.truckerload.sync.telegram.isStartCommand
import com.truckerload.sync.telegram.poisonDecision
import com.truckerload.sync.telegram.shouldPairOnStart
import com.truckerload.sync.telegram.telegramStartPayload
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelegramPairingTest {

    @Test
    fun pairingCodeIsStableUntilConsumedAndSingleUse() = runBlocking {
        val store = SettingsDataStore(RuntimeEnvironment.getApplication())
        val code = store.getOrCreateTelegramPairingCode()
        assertEquals(8, code.length)
        assertEquals(code, store.getOrCreateTelegramPairingCode())

        assertFalse(store.consumeTelegramPairingCode("WRONG123"))
        assertFalse(store.consumeTelegramPairingCode(""))
        assertTrue(store.consumeTelegramPairingCode(code.lowercase()))
        assertFalse(store.consumeTelegramPairingCode(code))
        assertNotEquals(code, store.getOrCreateTelegramPairingCode())
    }

    @Test
    fun unpairClearsChatAndRotatesCode() = runBlocking {
        val store = SettingsDataStore(RuntimeEnvironment.getApplication())
        store.saveTelegramChatId(42L)
        assertEquals(42L, store.getTelegramChatIdOnce())
        assertEquals(42L, store.observeTelegramChatId().first())
        val before = store.getOrCreateTelegramPairingCode()

        store.clearTelegramChatId()

        assertNull(store.getTelegramChatIdOnce())
        assertNull(store.observeTelegramChatId().first())
        assertNotEquals(before, store.getOrCreateTelegramPairingCode())
    }

    @Test
    fun startPayloadNeedsTheStartCommandWithAnArgument() {
        assertEquals("ABC23XYZ", telegramStartPayload("/start ABC23XYZ"))
        assertEquals("ABC23XYZ", telegramStartPayload("  /start@my_bot  ABC23XYZ "))
        assertNull(telegramStartPayload("/start"))
        assertNull(telegramStartPayload("/starter ABC"))
        assertNull(telegramStartPayload("hello /start ABC"))
    }

    @Test
    fun startButtonIsAStartCommandAndPairsAPrivateChat() {
        assertTrue(isStartCommand("/start"))
        assertTrue(isStartCommand(" /START "))
        assertTrue(isStartCommand("/start@TruckoRigBot"))
        assertTrue(isStartCommand("/start ABC"))
        assertFalse(isStartCommand("/starter"))
        assertFalse(isStartCommand("hello"))

        assertFalse(shouldPairOnStart("/start", isCallbackQuery = false, chatType = "private"))
        assertTrue(
            shouldPairOnStart(
                "/start",
                isCallbackQuery = false,
                chatType = "private",
                bareWindowOpen = true,
            ),
        )
        assertTrue(
            shouldPairOnStart(
                "/start ABC",
                isCallbackQuery = false,
                chatType = "private",
                codeAccepted = true,
            ),
        )
        assertFalse(
            shouldPairOnStart(
                "/start WRONG",
                isCallbackQuery = false,
                chatType = "private",
                codeAccepted = false,
                bareWindowOpen = true,
            ),
        )
        assertFalse(shouldPairOnStart("/start", isCallbackQuery = true, chatType = "private", bareWindowOpen = true))
        assertFalse(shouldPairOnStart("/start", isCallbackQuery = false, chatType = "group", bareWindowOpen = true))
        assertFalse(shouldPairOnStart("Trip ID: T-1", isCallbackQuery = false, chatType = "private"))
    }

    @Test
    fun bareStartWindowIsTenMinutes() {
        val now = 1_000_000L
        assertFalse(bareStartWindowOpen(untilMillis = now, nowMillis = now))
        assertTrue(bareStartWindowOpen(untilMillis = now + 1, nowMillis = now))
        assertFalse(bareStartWindowOpen(untilMillis = 0L, nowMillis = now))
    }

    @Test
    fun infrastructureFailuresRetryAndParseFailuresDoNot() {
        assertTrue(isInfrastructureFailure(IOException("offline")))
        assertTrue(isInfrastructureFailure(IllegalStateException("wrap", IOException("db"))))
        assertTrue(isInfrastructureFailure(SQLiteException("locked")))
        assertTrue(isInfrastructureFailure(KeystoreLockedException(IllegalStateException("locked"))))
        assertFalse(isInfrastructureFailure(IllegalArgumentException("bad rate")))
        assertEquals(PoisonDecision.RETRY, poisonDecision(1))
        assertEquals(PoisonDecision.RETRY, poisonDecision(2))
        assertEquals(PoisonDecision.DEAD_LETTER, poisonDecision(3))
    }

    @Test
    fun pairHintIsSentOncePerChat() {
        val prefs = RuntimeEnvironment.getApplication()
            .getSharedPreferences("pair-hint-test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        assertTrue(TelegramPairHint.markIfFirst(prefs, "42"))
        assertFalse(TelegramPairHint.markIfFirst(prefs, "42"))
        assertTrue(TelegramPairHint.markIfFirst(prefs, "99"))
        assertFalse(TelegramPairHint.markIfFirst(prefs, ""))
    }
}
