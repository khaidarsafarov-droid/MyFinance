package com.truckerload.presentation.screens.map

import java.util.concurrent.TimeUnit

/** Analytics window for the geographic efficiency map. */
enum class MapPeriod {
    WEEK,
    MONTH,
    YEAR,
    ;

    val windowMs: Long
        get() = when (this) {
            WEEK -> TimeUnit.DAYS.toMillis(7)
            MONTH -> TimeUnit.DAYS.toMillis(30)
            YEAR -> TimeUnit.DAYS.toMillis(365)
        }
}

/** Period the map opens on, and whether an empty week was widened. */
data class MapPeriodChoice(val period: MapPeriod, val widenedFromEmptyWeek: Boolean)

/**
 * Keeps a period the driver picked. The default week widens to month, then year,
 * when that week has no loads but a wider window does.
 */
@Suppress("MaxLineLength")
fun chooseMapPeriod(requested: MapPeriod, userChosen: Boolean, weekReports: Int, monthReports: Int, yearReports: Int): MapPeriodChoice {
    if (userChosen || requested != MapPeriod.WEEK) {
        return MapPeriodChoice(period = requested, widenedFromEmptyWeek = false)
    }
    val period = when {
        weekReports > 0 -> MapPeriod.WEEK
        monthReports > 0 -> MapPeriod.MONTH
        yearReports > 0 -> MapPeriod.YEAR
        else -> MapPeriod.WEEK
    }
    return MapPeriodChoice(
        period = period,
        widenedFromEmptyWeek = period != MapPeriod.WEEK,
    )
}
