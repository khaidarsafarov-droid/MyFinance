package com.truckerload.data.preferences

import android.content.Context
import androidx.core.content.edit
import androidx.datastore.preferences.core.edit

/** "System language": forget the in-app choice (and the old prefs tag) so the phone's language wins. */
suspend fun SettingsDataStore.clearLanguage() {
    appContext.settingsDataStore.edit { prefs -> prefs.remove(KEY_LANGUAGE) }
    val legacy = appContext.getSharedPreferences(SettingsDataStore.SYNC_PREFS_NAME, Context.MODE_PRIVATE)
    legacy.edit { remove(SettingsDataStore.KEY_LANGUAGE_TAG) }
}
