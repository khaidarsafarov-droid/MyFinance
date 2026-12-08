package com.truckerload.presentation.screens.add

import com.truckerload.domain.parser.DecimalInput
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.domain.units.MeasurementUnits

/**
 * Parser drafts store miles. The form shows the driver's unit, so a later
 * [MeasurementUnits.storedDistance] converts once on save instead of twice.
 */
internal object ManualLoadDraftMiles {
    fun forForm(rawMiles: String): String = forForm(rawMiles, DisplayUnits.isMetric)

    fun forForm(rawMiles: String, metric: Boolean): String {
        val miles = if (metric) DecimalInput.parse(rawMiles) else null
        return if (miles == null) {
            rawMiles
        } else {
            MeasurementUnits.formatInput(MeasurementUnits.displayDistance(miles, metric = true))
        }
    }
}
