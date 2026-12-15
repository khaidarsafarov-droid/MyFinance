package com.truckerload.sync.telegram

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
 * A private `/start` pairs only when it carries the current 8-character pairing code.
 * A bare `/start` (Telegram's Start button) never pairs, and a wrong code never pairs.
 * Group chats and callback taps never pair.
 */
@Suppress("MaxLineLength")
internal fun shouldPairOnStart(text: String, isCallbackQuery: Boolean, chatType: String, codeAccepted: Boolean = false): Boolean {
    val isPrivate = chatType == "private" || chatType.isBlank()
    val start = !isCallbackQuery && isPrivate && isStartCommand(text)
    val hasCode = telegramStartPayload(text) != null
    return start && hasCode && codeAccepted
}

/**
 * Binds [chatId] only when `/start` carries the current pairing code. A bare or wrong
 * `/start` does not bind.
 */
@Suppress("MaxLineLength")
internal suspend fun acceptPairingStart(settings: SettingsDataStore, update: TelegramUpdate, chatId: Long): Boolean {
    val privateStart = !update.isCallbackQuery &&
        (update.chatType == "private" || update.chatType.isBlank()) &&
        isStartCommand(update.text)
    val payload = if (privateStart) telegramStartPayload(update.text) else null
    val codeAccepted = payload?.let { settings.consumeTelegramPairingCode(it) } == true
    val pair = shouldPairOnStart(
        text = update.text,
        isCallbackQuery = update.isCallbackQuery,
        chatType = update.chatType,
        codeAccepted = codeAccepted,
    )
    if (pair) {
        settings.saveTelegramChatId(chatId)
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
