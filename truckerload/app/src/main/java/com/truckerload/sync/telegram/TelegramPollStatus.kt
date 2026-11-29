package com.truckerload.sync.telegram

import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * When Telegram last answered a getUpdates call, for the «Последняя проверка» line in Settings.
 * Written by the foreground long-poll and by the background worker, since both run the same engine.
 * Stored in the per-account sync prefs, so one account never shows another one's time.
 */
object TelegramPollStatus {
    const val KEY_LAST_POLL_SUCCESS_MS = "last_poll_success_ms"

    /** A long-poll returns every ~25 s; one write per half minute keeps the prefs file quiet. */
    const val MIN_WRITE_INTERVAL_MS = 30_000L

    fun record(prefs: SharedPreferences, nowMs: Long) {
        val last = prefs.getLong(KEY_LAST_POLL_SUCCESS_MS, 0L)
        if (last in 1..nowMs && nowMs - last < MIN_WRITE_INTERVAL_MS) return
        prefs.edit { putLong(KEY_LAST_POLL_SUCCESS_MS, nowMs) }
    }

    fun lastSuccessMs(prefs: SharedPreferences): Long = prefs.getLong(KEY_LAST_POLL_SUCCESS_MS, 0L)
}
