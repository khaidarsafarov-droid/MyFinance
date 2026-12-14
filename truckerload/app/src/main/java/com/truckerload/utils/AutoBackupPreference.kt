package com.truckerload.utils

import android.content.Context
import androidx.core.content.edit
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * On/off switch for the debounced on-device auto backup. On by default, so drivers who never
 * open Settings keep the safety copy they always had.
 */
object AutoBackupPreference {
    private const val PREFS = "auto_backup_settings"
    private const val KEY_ENABLED = "enabled"

    fun isEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_ENABLED, enabled)
        }
    }

    /** Time of the newest auto-backup file, or null when none exists. Blocking I/O. */
    fun newestCopyMillis(context: Context): Long? =
        BackupService.getAutoBackups(context).maxOfOrNull { it.lastModified() }?.takeIf { it > 0L }
}

/** What the Settings auto-backup row says. */
sealed interface AutoBackupStatus {
    /** Switched on; the newest copy is still being looked up. */
    data object On : AutoBackupStatus

    data object Off : AutoBackupStatus

    /** Switched on but nothing has been saved yet (empty journal or no edits since install). */
    data object NoCopyYet : AutoBackupStatus

    data class LastCopy(val millis: Long) : AutoBackupStatus

    companion object {
        fun resolve(enabled: Boolean, lookedUp: Boolean, newestMillis: Long?): AutoBackupStatus = when {
            !enabled -> Off
            !lookedUp -> On
            newestMillis == null || newestMillis <= 0L -> NoCopyYet
            else -> LastCopy(newestMillis)
        }

        fun formatTime(millis: Long, locale: Locale): String =
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(millis))
    }
}
