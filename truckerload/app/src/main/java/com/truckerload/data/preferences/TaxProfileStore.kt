package com.truckerload.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.truckerload.domain.tax.DriverType
import com.truckerload.domain.tax.FilingStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Driver's tax profile. [driverType] null = never picked (inferred from the data);
 * [allowNetFallback] null = never decided (on when a paycheck in the year lacks gross).
 */
data class TaxProfile(
    val driverType: DriverType? = null,
    val filingStatus: FilingStatus = FilingStatus.SINGLE,
    val allowNetFallback: Boolean? = null,
)

/**
 * Stage-1 per-user tax profile in SharedPreferences;
 * [com.truckerload.data.repository.TaxRepository] moves it into Room once.
 */
@Suppress("MaxLineLength") // ktlint keeps a signature that fits 140 on one line.
class TaxProfileStore(context: Context, userId: String = AuthStore(context).currentUserIdOrNull() ?: AccountIds.LOCAL_DEV) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        "truckerload_tax_profile_${AccountIds.sanitizeFilePart(userId)}",
        Context.MODE_PRIVATE,
    )

    private val _profile = MutableStateFlow(read())
    val profile: StateFlow<TaxProfile> = _profile.asStateFlow()

    private fun read(): TaxProfile = TaxProfile(
        driverType = DriverType.fromKey(prefs.getString(KEY_DRIVER_TYPE, null)),
        filingStatus = FilingStatus.fromKey(prefs.getString(KEY_FILING_STATUS, null)),
        allowNetFallback = if (prefs.contains(KEY_NET_FALLBACK)) prefs.getBoolean(KEY_NET_FALLBACK, false) else null,
    )

    fun update(transform: (TaxProfile) -> TaxProfile) {
        val next = transform(_profile.value)
        prefs.edit(commit = true) {
            if (next.driverType == null) remove(KEY_DRIVER_TYPE) else putString(KEY_DRIVER_TYPE, next.driverType.key)
            putString(KEY_FILING_STATUS, next.filingStatus.key)
            val allowNet = next.allowNetFallback
            if (allowNet == null) remove(KEY_NET_FALLBACK) else putBoolean(KEY_NET_FALLBACK, allowNet)
        }
        _profile.value = next
    }

    /** Drops the old preferences after the profile moved to Room. */
    fun clear() {
        prefs.edit(commit = true) { clear() }
        _profile.value = TaxProfile()
    }

    private companion object {
        const val KEY_DRIVER_TYPE = "driver_type"
        const val KEY_FILING_STATUS = "filing_status"
        const val KEY_NET_FALLBACK = "allow_net_fallback_on_missing_gross"
    }
}
