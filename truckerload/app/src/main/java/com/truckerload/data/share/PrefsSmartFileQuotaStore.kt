package com.truckerload.data.share

import android.content.Context
import androidx.core.content.edit
import com.truckerload.domain.share.SmartFileQuotaStore

/** Local YYYY-MM counter. A new month starts at zero because the key changes. */
class PrefsSmartFileQuotaStore(context: Context) : SmartFileQuotaStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    override fun used(monthKey: String): Int = prefs.getInt(key(monthKey), 0)

    override fun increment(monthKey: String): Int {
        val next = used(monthKey) + 1
        prefs.edit { putInt(key(monthKey), next) }
        return next
    }

    private fun key(monthKey: String): String = "used_$monthKey"

    private companion object {
        const val PREFS = "truckerload_smart_file_quota"
    }
}
