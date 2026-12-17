package com.truckerload.data.backup

import android.content.Context
import com.truckerload.R

object BackupRestoreErrors {
    fun userMessage(context: Context, error: Throwable): String {
        if (error is BackupRestoreException) {
            return context.getString(error.messageResId, *error.formatArgs)
        }
        val detail = error.message?.trim().orEmpty()
        return when {
            detail.isEmpty() -> context.getString(R.string.backup_restore_bad_format)
            isTechnical(detail) -> context.getString(R.string.backup_restore_generic_failure)
            else -> context.getString(R.string.settings_restore_error, detail)
        }
    }

    /** File paths and exception class names mean nothing to a driver (5#11). */
    internal fun isTechnical(detail: String): Boolean =
        '/' in detail || '\\' in detail || "Exception" in detail || "SQLITE" in detail.uppercase()
}
