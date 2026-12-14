package com.truckerload.presentation.screens.home

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/** Persisted "Compact cards" journal density. */
internal object HomeCompactMode {
    private const val PREFS = "home_journal"
    private const val KEY = "compact_cards"
    private var loaded = false

    var enabled by mutableStateOf(false)
        private set

    fun load(context: Context) {
        if (loaded) return
        enabled = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
        loaded = true
    }

    fun set(context: Context, value: Boolean) {
        enabled = value
        loaded = true
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit { putBoolean(KEY, value) }
    }
}
