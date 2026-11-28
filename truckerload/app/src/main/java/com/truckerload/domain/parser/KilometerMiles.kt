package com.truckerload.domain.parser

import com.truckerload.domain.units.MeasurementUnits

/**
 * Kilometre distances (`540 km`, `870 км`, `1,200 kilometres`) as canonical miles: only a fallback
 * when a text has no mile figure at all, so every RPM in the app keeps one unit.
 */
internal object KilometerMiles {
    private val kmSuffix = Regex(
        """(?<![\d$.,/])(\d[\d,]*(?:\.\d+)?)\s*(?:km|км|kilomet(?:er|re)s?|километр\p{L}*)(?![\p{L}/])""",
        RegexOption.IGNORE_CASE,
    )
    private const val DEADHEAD_LOOKBACK = 24
    private val deadhead = Regex("deadhead|empty|порожн|пустой", RegexOption.IGNORE_CASE)
    private const val TENTHS = 10.0

    /** Plausible loaded distance in miles, the same bounds the rate-con and chat parsers use. */
    const val KM_MIN_MILES = 20.0
    const val KM_MAX_MILES = 5_000.0

    /** First kilometre figure whose mile value falls in [range], rounded to 0.1 mi. */
    fun firstAsMiles(text: String, range: ClosedFloatingPointRange<Double>): Double? {
        for (m in kmSuffix.findAll(text)) {
            val before = text.substring(maxOf(0, m.range.first - DEADHEAD_LOOKBACK), m.range.first)
            val km = m.groupValues[1].replace(",", "").toDoubleOrNull()?.takeUnless { deadhead.containsMatchIn(before) }
            val miles = km?.let { Math.round(it / MeasurementUnits.MILES_TO_KM * TENTHS) / TENTHS }
            if (miles != null && miles in range) return miles
        }
        return null
    }
}
