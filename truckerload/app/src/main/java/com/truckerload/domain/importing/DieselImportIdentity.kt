package com.truckerload.domain.importing

import com.truckerload.domain.model.Diesel
import com.truckerload.utils.formatIsoDate
import java.util.Locale

/** Same calendar day, volume, and paid amount — the import duplicate key. */
object DieselImportIdentity {

    private const val VOLUME_DECIMALS = 3

    fun key(fill: Diesel): String {
        val day = formatIsoDate(fill.addedAt)
        val volume = fill.gallons?.let { gallons ->
            String.format(Locale.US, "%.${VOLUME_DECIMALS}f", gallons)
        }.orEmpty()
        return "$day|$volume|${fill.totalAmount.cents}"
    }
}
