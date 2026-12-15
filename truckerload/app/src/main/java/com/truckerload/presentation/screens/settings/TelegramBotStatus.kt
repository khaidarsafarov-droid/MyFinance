package com.truckerload.presentation.screens.settings

import android.content.Context
import android.text.format.DateFormat
import androidx.annotation.StringRes
import com.truckerload.R
import java.util.Calendar
import java.util.Date

/** Why the Telegram bot can or cannot answer right now, the first failing check wins. */
internal enum class TelegramBotState(@StringRes val labelRes: Int, val answers: Boolean) {
    PREMIUM_REQUIRED(R.string.settings_telegram_state_premium, false),
    NOT_CONNECTED(R.string.settings_telegram_status_not_connected, false),
    KEY_REJECTED(R.string.settings_telegram_key_rejected, false),
    CHAT_NOT_LINKED(R.string.settings_telegram_state_chat, false),
    OFFLINE(R.string.settings_telegram_state_offline, false),
    ONLINE(R.string.settings_telegram_state_online, true),
    ;

    /** The «Последняя проверка» line only means something once the bot is allowed to poll. */
    val showsLastCheck: Boolean get() = this == CHAT_NOT_LINKED || this == OFFLINE || this == ONLINE
}

/** Honest bot status: facts the app can check, never a promised polling interval. */
internal object TelegramBotStatus {
    /** Priority: Premium, key, linked chat, internet. */
    fun resolve(
        premium: Boolean,
        hasToken: Boolean,
        chatLinked: Boolean,
        online: Boolean,
        keyRejected: Boolean = false,
    ): TelegramBotState = when {
        !premium -> TelegramBotState.PREMIUM_REQUIRED
        !hasToken -> TelegramBotState.NOT_CONNECTED
        keyRejected -> TelegramBotState.KEY_REJECTED
        !chatLinked -> TelegramBotState.CHAT_NOT_LINKED
        !online -> TelegramBotState.OFFLINE
        else -> TelegramBotState.ONLINE
    }

    /** «Последняя проверка: 14:32»; with the date when it was not today. Never when nothing was recorded. */
    fun lastCheckText(context: Context, lastSuccessMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (lastSuccessMs <= 0L) return context.getString(R.string.settings_telegram_last_check_never)
        val time = DateFormat.getTimeFormat(context).format(Date(lastSuccessMs))
        val value = if (sameDay(lastSuccessMs, nowMs)) {
            time
        } else {
            "${DateFormat.getMediumDateFormat(context).format(Date(lastSuccessMs))} $time"
        }
        return context.getString(R.string.settings_telegram_last_check, value)
    }

    private fun sameDay(a: Long, b: Long): Boolean {
        val ca = Calendar.getInstance().apply { timeInMillis = a }
        val cb = Calendar.getInstance().apply { timeInMillis = b }
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) &&
            ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }
}
