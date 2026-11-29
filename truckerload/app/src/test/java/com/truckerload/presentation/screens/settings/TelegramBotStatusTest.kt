package com.truckerload.presentation.screens.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.truckerload.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ru-rRU")
class TelegramBotStatusTest {

    private fun resolve(premium: Boolean = true, token: Boolean = true, chat: Boolean = true, online: Boolean = true) =
        TelegramBotStatus.resolve(premium, token, chat, online)

    @Test
    fun premiumIsCheckedFirst() {
        assertEquals(
            TelegramBotState.PREMIUM_REQUIRED,
            resolve(premium = false, token = false, chat = false, online = false),
        )
    }

    @Test
    fun thenKeyThenChatThenInternet() {
        assertEquals(TelegramBotState.NOT_CONNECTED, resolve(token = false, chat = false, online = false))
        assertEquals(TelegramBotState.CHAT_NOT_LINKED, resolve(chat = false, online = false))
        assertEquals(TelegramBotState.OFFLINE, resolve(online = false))
        assertEquals(TelegramBotState.ONLINE, resolve())
    }

    @Test
    fun onlyOnlineLightsTheDot() {
        TelegramBotState.entries.forEach { assertEquals(it == TelegramBotState.ONLINE, it.answers) }
    }

    @Test
    fun lastCheckLineOnlyWhereThePhoneMayPoll() {
        assertFalse(TelegramBotState.PREMIUM_REQUIRED.showsLastCheck)
        assertFalse(TelegramBotState.NOT_CONNECTED.showsLastCheck)
        assertTrue(TelegramBotState.CHAT_NOT_LINKED.showsLastCheck)
        assertTrue(TelegramBotState.OFFLINE.showsLastCheck)
        assertTrue(TelegramBotState.ONLINE.showsLastCheck)
    }

    @Test
    fun stateLabels_areTheShortReasonsInRussian() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Нужен Premium", context.getString(TelegramBotState.PREMIUM_REQUIRED.labelRes))
        assertEquals("На связи", context.getString(TelegramBotState.ONLINE.labelRes))
        assertTrue(context.getString(TelegramBotState.CHAT_NOT_LINKED.labelRes).startsWith("Чат не привязан"))
        assertTrue(context.getString(TelegramBotState.OFFLINE.labelRes).startsWith("Нет интернета"))
    }

    @Test
    fun lastCheck_neverRecorded_saysSo() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(
            context.getString(R.string.settings_telegram_last_check_never),
            TelegramBotStatus.lastCheckText(context, 0L),
        )
    }

    @Test
    fun lastCheck_today_showsOnlyTheTime() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val now = at(2026, Calendar.NOVEMBER, 28, 14, 32)
        val text = TelegramBotStatus.lastCheckText(context, now - 5 * 60_000L, now)
        assertTrue(text, text.startsWith("Последняя проверка: "))
        assertTrue(text, text.contains("14:27"))
        assertFalse(text, text.contains("2026"))
    }

    @Test
    fun lastCheck_anotherDay_addsTheDate() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val now = at(2026, Calendar.NOVEMBER, 28, 9, 0)
        val earlier = at(2026, Calendar.NOVEMBER, 26, 23, 40)
        val text = TelegramBotStatus.lastCheckText(context, earlier, now)
        assertTrue(text, text.contains("23:40"))
        assertTrue(text, text.length > "Последняя проверка: 23:40".length)
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply { set(year, month, day, hour, minute, 0) }.timeInMillis
}
