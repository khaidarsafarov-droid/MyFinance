package com.truckerload.presentation.screens.feedback

import android.content.Context
import androidx.core.content.edit

/**
 * Keeps the typed message if the driver leaves the screen before sending (iOS keeps it in
 * scene storage). Cleared when the driver finishes from the "mail app was opened" screen.
 */
internal object FeedbackDraftStore {
    private const val PREFS = "feedback_draft"
    private const val KEY_MESSAGE = "message"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context): String = prefs(context).getString(KEY_MESSAGE, "").orEmpty()

    fun save(context: Context, message: String) {
        prefs(context).edit { putString(KEY_MESSAGE, message) }
    }

    fun clear(context: Context) {
        prefs(context).edit { remove(KEY_MESSAGE) }
    }
}
