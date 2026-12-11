package com.truckerload.sync.telegram

import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Update ids that already produced their reply. A later sync pass that receives
 * the same getUpdates row (offset not confirmed yet, or two pollers) must not
 * handle it again.
 */
internal class TelegramHandledUpdateLedger(private val prefs: SharedPreferences) {
    fun isHandled(updateId: Long): Boolean {
        if (updateId <= 0L) return false
        synchronized(lock) { return read().contains(updateId) }
    }

    fun markHandled(updateId: Long) {
        if (updateId <= 0L) return
        synchronized(lock) {
            val ids = read()
            if (updateId in ids) return
            val next = (ids + updateId).takeLast(Byte.MAX_VALUE.toInt())
            prefs.edit(commit = true) { putString(KEY, next.joinToString(",")) }
        }
    }

    private fun read(): List<Long> = prefs.getString(KEY, null).orEmpty().split(',').mapNotNull { it.toLongOrNull() }

    private companion object {
        private val lock = Any()
        private const val KEY = "tg_handled_update_ids"
    }
}
