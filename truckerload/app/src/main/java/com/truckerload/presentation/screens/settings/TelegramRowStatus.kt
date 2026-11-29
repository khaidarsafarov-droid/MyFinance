package com.truckerload.presentation.screens.settings

import androidx.annotation.StringRes
import com.truckerload.R

/** Subtitle of the Settings «Telegram-бот» row: the real state, so the lock is never a surprise. */
internal object TelegramRowStatus {
    @StringRes
    fun subtitleRes(premiumUnlocked: Boolean, hasToken: Boolean, chatLinked: Boolean): Int = when {
        !premiumUnlocked -> R.string.settings_row_telegram_locked
        !hasToken -> R.string.settings_telegram_status_not_connected
        !chatLinked -> R.string.settings_row_telegram_waiting
        else -> R.string.settings_row_telegram_connected
    }
}

/** Whether the bot's @username (needed for the Start deep link) is known yet. */
internal enum class BotLookup { LOADING, READY, FAILED }
