package com.truckerload.domain.finance

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

/** Integer rounding helpers shared by every finance surface (half away from zero). */
object FinanceMath {
    private const val MILLI = 1000L
    private const val CENTS_PER_DOLLAR = 100.0
    private const val HALF = 0.5

    /** a / b rounded to the nearest integer, ties away from zero. */
    fun divHalfAway(a: Long, b: Long): Long {
        require(b != 0L) { "division by zero" }
        val negative = (a < 0) != (b < 0)
        val na = abs(a)
        val nb = abs(b)
        val q = (2 * na + nb) / (2 * nb)
        return if (negative) -q else q
    }

    /** Cents per mile, half away from zero; null when [miles] <= 0. */
    @Suppress("ReturnCount")
    fun perMileCents(cents: Long, miles: Double): Long? {
        if (miles <= 0.0) return null
        val milliMiles = (miles * MILLI).roundToLong()
        if (milliMiles <= 0L) return null
        return divHalfAway(cents * MILLI, milliMiles)
    }

    /** Legacy Double dollars to cents, half away from zero. */
    fun dollarsToCents(dollars: Double): Long {
        val scaled = dollars * CENTS_PER_DOLLAR
        val r = floor(abs(scaled) + HALF).toLong()
        return if (scaled < 0) -r else r
    }
}
