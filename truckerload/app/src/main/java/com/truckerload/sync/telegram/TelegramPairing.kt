package com.truckerload.sync.telegram

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import com.truckerload.data.local.KeystoreLockedException
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.remote.TelegramUpdate
import java.io.IOException
import java.util.concurrent.TimeoutException

/** `/start`, `/start@bot`, or `/start <code>` — the Telegram Start button sends the first form. */
internal fun isStartCommand(text: String): Boolean {
    val trimmed = text.trim()
    return trimmed.equals("/start", ignoreCase = true) ||
        trimmed.startsWith("/start@", ignoreCase = true) ||
        trimmed.startsWith("/start ", ignoreCase = true)
}

/** `/start ABC` or `/start@bot ABC` → `ABC`; null when it is not `/start` or has no argument. */
internal fun telegramStartPayload(text: String): String? {
    if (!isStartCommand(text)) return null
    return text.trim().substringAfter(' ', missingDelimiterValue = "").trim().takeIf { it.isNotEmpty() }
}

/**
 * How long a bare `/start` (Telegram's Start button, no code) may pair after the driver
 * taps "Open bot and pair" in the app. iOS should use the same 10-minute window.
 */
internal const val TELEGRAM_BARE_START_WINDOW_MS = 10L * 60L * 1000L

/**
 * A private `/start` pairs only when the code matches, or when it is a bare Start button
 * and [bareWindowOpen] is still inside [TELEGRAM_BARE_START_WINDOW_MS]. A wrong code does
 * not pair, even while that window is open. Group chats and callback taps never pair.
 */
internal fun shouldPairOnStart(
    text: String,
    isCallbackQuery: Boolean,
    chatType: String,
    codeAccepted: Boolean = false,
    bareWindowOpen: Boolean = false,
): Boolean {
    val isPrivate = chatType == "private" || chatType.isBlank()
    val start = !isCallbackQuery && isPrivate && isStartCommand(text)
    val bare = telegramStartPayload(text) == null
    return start && if (bare) bareWindowOpen else codeAccepted
}

/** True while [untilMillis] is still in the future. */
internal fun bareStartWindowOpen(untilMillis: Long, nowMillis: Long): Boolean = untilMillis > nowMillis

/**
 * Shared by the settings button and the bot poller. A bare `/start` pairs only while this
 * window is open. Local-only; not a secret.
 */
internal object TelegramPairWindow {
    private const val PREFS = "telegram_pair_window"
    private const val KEY_UNTIL = "until"

    fun open(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        prefs(context).edit { putLong(KEY_UNTIL, nowMillis + TELEGRAM_BARE_START_WINDOW_MS) }
    }

    fun close(context: Context) {
        prefs(context).edit { remove(KEY_UNTIL) }
    }

    fun isOpen(context: Context, nowMillis: Long = System.currentTimeMillis()): Boolean =
        bareStartWindowOpen(prefs(context).getLong(KEY_UNTIL, 0L), nowMillis)

    @Suppress("MaxLineLength")
    private fun prefs(context: Context): SharedPreferences = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/**
 * Binds [chatId] when `/start` carries the current pairing code, or when it is a bare
 * Start during the window opened by the in-app button. A wrong code is not consumed
 * from a group or a callback, and it does not bind.
 */
@Suppress("MaxLineLength")
internal suspend fun acceptPairingStart(context: Context, settings: SettingsDataStore, update: TelegramUpdate, chatId: Long): Boolean {
    val privateStart = !update.isCallbackQuery &&
        (update.chatType == "private" || update.chatType.isBlank()) &&
        isStartCommand(update.text)
    val payload = if (privateStart) telegramStartPayload(update.text) else null
    val codeAccepted = payload?.let { settings.consumeTelegramPairingCode(it) } == true
    val bareWindow = privateStart && payload == null && TelegramPairWindow.isOpen(context)
    val pair = shouldPairOnStart(
        text = update.text,
        isCallbackQuery = update.isCallbackQuery,
        chatType = update.chatType,
        codeAccepted = codeAccepted,
        bareWindowOpen = bareWindow,
    )
    if (pair) {
        settings.saveTelegramChatId(chatId)
        TelegramPairWindow.close(context)
        Log.i(TAG, "Paired Telegram chatId=$chatId via /start")
    }
    return pair
}

/**
 * Parse and user-input failures are told to the driver and marked handled.
 * Database, network, and I/O failures must propagate so the poller can retry and dead-letter.
 */
internal enum class PoisonDecision { RETRY, DEAD_LETTER }

/** Attempt [tries] is 1-based. The last allowed attempt dead-letters instead of retrying. */
internal fun poisonDecision(tries: Int, maxTries: Int = TELEGRAM_POISON_ATTEMPTS): PoisonDecision =
    if (tries < maxTries) PoisonDecision.RETRY else PoisonDecision.DEAD_LETTER

internal fun isInfrastructureFailure(error: Throwable): Boolean {
    var current: Throwable? = error
    var depth = 0
    while (current != null && depth < CAUSE_LIMIT) {
        if (isInfrastructureType(current)) return true
        current = current.cause
        depth++
    }
    return false
}

private fun isInfrastructureType(error: Throwable): Boolean = error is IOException ||
    error is java.sql.SQLException ||
    error is android.database.SQLException ||
    error is TimeoutException ||
    error is KeystoreLockedException

/**
 * The pair instruction is sent at most once per chat. Replaying a backlog of old
 * updates (offset reset after an update) must not flood the chat with the same text.
 * A foreign chat uses the same once-only mark, with its own key.
 */
internal object TelegramPairHint {
    fun markIfFirst(prefs: SharedPreferences, chatId: String): Boolean {
        if (chatId.isBlank()) return false
        val key = "pair_hint_$chatId"
        if (prefs.getBoolean(key, false)) return false
        prefs.edit { putBoolean(key, true) }
        return true
    }
}

private const val TAG = "TelegramBotSync"
private const val TELEGRAM_POISON_ATTEMPTS = 3
private const val CAUSE_LIMIT = 8
