package com.truckerload.data.preferences

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Report-only name. It is not written to the driver profile. */
@Singleton
class AnalyticsShareNameStore @Inject constructor(
    @ApplicationContext context: Context,
) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS,
        Context.MODE_PRIVATE,
    )

    fun given(): String = prefs.getString(KEY_GIVEN, "").orEmpty()

    fun family(): String = prefs.getString(KEY_FAMILY, "").orEmpty()

    fun save(given: String, family: String) {
        prefs.edit {
            putString(KEY_GIVEN, given.trim())
            putString(KEY_FAMILY, family.trim())
        }
    }

    private companion object {
        const val PREFS = "truckerload_analytics_share_name"
        const val KEY_GIVEN = "report_given_name"
        const val KEY_FAMILY = "report_family_name"
    }
}
