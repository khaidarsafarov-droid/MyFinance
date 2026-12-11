package com.truckerload.presentation.screens.add

import com.truckerload.domain.model.Diesel
import com.truckerload.domain.money.UnitPrice
import com.truckerload.utils.formatIsoDate

/** Edit-form text for a stored price, without trailing zeros. */
internal fun formatAmount(value: UnitPrice): String {
    val text = value.formatPlain().trimEnd('0').trimEnd('.')
    return text.ifEmpty { "0" }
}

internal fun formatAmount(value: Double): String = if (value % 1.0 == 0.0) {
    value.toLong().toString()
} else {
    String.format(java.util.Locale.US, "%.2f", value)
}

/** Picker value for an existing fill: [Diesel.addedAt] when it is on the fill date, else the fill date at noon. */
internal fun Diesel.pickerMillis(): Long = if (formatIsoDate(addedAt) == businessDate) addedAt else fillMillis

internal const val KEY_ORIGINAL_ADDED_AT = "diesel_original_added_at"
