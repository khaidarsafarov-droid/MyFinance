package com.truckerload.sync.telegram

import android.content.Context
import androidx.core.content.edit
import java.security.MessageDigest

/**
 * Remembers that Telegram rejected the saved bot token (HTTP 401), so the poller stays stopped
 * and Settings shows "Key rejected by Telegram". Only a SHA-256 fingerprint of the token is
 * stored, never the token itself; saving a different token clears the state automatically.
 */
object TelegramTokenHealth {
    private const val PREFS = "telegram_token_health"
    private const val KEY_REJECTED_FP = "rejected_fingerprint"

    @Volatile
    private var appContext: Context? = null

    fun install(context: Context) {
        appContext = context.applicationContext
    }

    internal fun fingerprint(token: String): String =
        MessageDigest.getInstance("SHA-256").digest(token.toByteArray())
            .joinToString("") { "%02x".format(it) }

    fun reportUnauthorized(token: String) {
        val ctx = appContext ?: return
        if (token.isBlank()) return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY_REJECTED_FP, fingerprint(token)) }
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { remove(KEY_REJECTED_FP) }
    }

    /** True when [token] is the same token Telegram rejected with 401. */
    fun isRejected(context: Context, token: String?): Boolean {
        if (token.isNullOrBlank()) return false
        val stored = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_REJECTED_FP, null) ?: return false
        return stored == fingerprint(token)
    }
}
