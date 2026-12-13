package com.truckerload.utils

import android.content.Context
import androidx.core.content.edit

/**
 * When the driver last had a copy of the journal off the live database: the newest on-device
 * auto copy or the last backup file made from Settings. Gallery Clean up uses it to warn
 * before deleting files (same idea as the iOS iCloud copy or last export).
 */
object LastBackup {
    private const val PREFS = "last_backup"
    private const val KEY_MANUAL = "manual_millis"

    fun recordManual(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putLong(KEY_MANUAL, nowMillis)
        }
    }

    /** Newest copy time, or null when there is none. Blocking I/O: call off the main thread. */
    fun newestMillis(context: Context): Long? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val manual = prefs.getLong(KEY_MANUAL, 0L)
        val auto = BackupService.getAutoBackups(context).maxOfOrNull { it.lastModified() } ?: 0L
        return newest(manual, auto)
    }

    internal fun newest(manual: Long, auto: Long): Long? = maxOf(manual, auto).takeIf { it > 0L }
}
