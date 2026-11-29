package com.truckerload.utils

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar

/**
 * Wall clock for week chips, day dots, and the home greeting.
 *
 * Production uses the device clock. Tests may replace [millis] with a
 * fixed instant so listing shots and UI tests stay on a consistent date.
 */
object AppTime {
    @Volatile
    var millis: () -> Long = { System.currentTimeMillis() }

    fun now(): Long = millis()

    /** Local calendar date for [now], so goal math and the day plan share one clock. */
    fun localDate(): LocalDate = Instant.ofEpochMilli(now()).atZone(ZoneId.systemDefault()).toLocalDate()

    fun calendar(): Calendar = Calendar.getInstance().apply { timeInMillis = now() }

    fun reset() {
        millis = { System.currentTimeMillis() }
    }
}
