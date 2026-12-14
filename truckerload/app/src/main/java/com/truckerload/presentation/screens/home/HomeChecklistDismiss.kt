package com.truckerload.presentation.screens.home

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow

/** Remembers that the driver closed the "Quick setup" checklist (the x button). */
internal object HomeChecklistDismiss {
    private const val PREFS = "home_checklist"
    private const val KEY = "dismissed"
    private val state = MutableStateFlow<Boolean?>(null)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun dismissed(context: Context): Boolean = prefs(context).getBoolean(KEY, false)

    fun dismiss(context: Context) {
        prefs(context).edit { putBoolean(KEY, true) }
        state.value = true
    }

    fun flow(context: Context): MutableStateFlow<Boolean?> {
        if (state.value == null) state.value = dismissed(context)
        return state
    }
}

@Composable
internal fun rememberChecklistDismissed(): Boolean {
    val context = LocalContext.current
    val flow = remember(context) { HomeChecklistDismiss.flow(context) }
    val value by flow.collectAsState()
    return value == true
}
