package com.truckerload.utils

import com.truckerload.domain.model.Load
import com.truckerload.domain.parser.ParseUtils

/** One rule for exported miles and RPM, shared by the CSV and the accountant workbook (5#18). */
internal object LoadExportMath {

    private const val CENTS_PER_DOLLAR = 100.0

    /** Loaded miles (typo-sanitized like the journal) plus deadhead. Pass a load with route metrics applied. */
    fun drivenMiles(metrics: Load): Double =
        ParseUtils.sanitizeLoadedMiles(metrics.totalMiles, metrics.totalRate) + metrics.deadheadMiles.coerceAtLeast(0.0)

    /** A cancelled load's TONU over deadhead is not a lane rate, so it exports 0. */
    fun ratePerMile(metrics: Load, miles: Double): Double =
        if (miles > 0 && !metrics.isCancelled) metrics.totalRate.cents / CENTS_PER_DOLLAR / miles else 0.0
}
