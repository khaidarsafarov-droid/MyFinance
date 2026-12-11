package com.truckerload.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.truckerload.domain.ratemap.RateMapDirection
import com.truckerload.domain.ratemap.RateMapMilesBasis
import com.truckerload.domain.ratemap.RateMapPeriod
import com.truckerload.domain.ratemap.RateMapPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Per-user Rate map choices in SharedPreferences. */
@Suppress("MaxLineLength") // ktlint keeps a signature that fits 140 on one line.
class RateMapPrefsStore(context: Context, userId: String = AuthStore(context).currentUserIdOrNull() ?: AccountIds.LOCAL_DEV) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        "truckerload_rate_map_${AccountIds.sanitizeFilePart(userId)}",
        Context.MODE_PRIVATE,
    )

    private val state = MutableStateFlow(read())
    val current: StateFlow<RateMapPrefs> = state.asStateFlow()

    private fun read(): RateMapPrefs = RateMapPrefs(
        direction = RateMapDirection.fromKey(prefs.getString(KEY_DIRECTION, null)),
        period = RateMapPeriod.fromKey(prefs.getString(KEY_PERIOD, null)),
        milesBasis = RateMapMilesBasis.fromKey(prefs.getString(KEY_MILES_BASIS, null)),
        selectedState = prefs.getString(KEY_SELECTED_STATE, null),
    )

    fun update(transform: (RateMapPrefs) -> RateMapPrefs) {
        val next = transform(state.value)
        prefs.edit(commit = true) {
            putString(KEY_DIRECTION, next.direction.key)
            putString(KEY_PERIOD, next.period.key)
            putString(KEY_MILES_BASIS, next.milesBasis.key)
            val code = next.selectedState
            if (code == null) remove(KEY_SELECTED_STATE) else putString(KEY_SELECTED_STATE, code)
        }
        state.value = next
    }

    private companion object {
        const val KEY_DIRECTION = "direction"
        const val KEY_PERIOD = "period"
        const val KEY_MILES_BASIS = "miles_basis"
        const val KEY_SELECTED_STATE = "selected_state"
    }
}
