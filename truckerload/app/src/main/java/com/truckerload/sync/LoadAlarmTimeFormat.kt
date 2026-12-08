package com.truckerload.sync

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Localized pickup and alarm clocks.
 * [is24Hour] is an input so a US phone set to 12-hour does not show 16:05.
 */
object LoadAlarmTimeFormat {

    private const val MINUTES_PER_HOUR = 60
    private const val MINUTES_IN_DAY = 24 * MINUTES_PER_HOUR

    fun format(epochMillis: Long, zone: ZoneId, locale: Locale, is24Hour: Boolean): String {
        val zoned = Instant.ofEpochMilli(epochMillis).atZone(zone)
        val clock = clockFormatter(locale, is24Hour).format(zoned)
        val zoneLabel = DateTimeFormatter.ofPattern("z", locale).format(zoned)
        return "$clock $zoneLabel"
    }

    fun formatMinutes(minutesFromMidnight: Int, is24Hour: Boolean, locale: Locale): String {
        val minutes = minutesFromMidnight.coerceIn(0, MINUTES_IN_DAY - 1)
        val time = LocalTime.of(minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
        val pattern = if (is24Hour) "HH:mm" else "h:mm a"
        return DateTimeFormatter.ofPattern(pattern, locale).format(time)
    }

    private fun clockFormatter(locale: Locale, is24Hour: Boolean): DateTimeFormatter {
        val pattern = DateTimeFormatterBuilder.getLocalizedDateTimePattern(
            FormatStyle.SHORT,
            FormatStyle.SHORT,
            IsoChronology.INSTANCE,
            locale,
        )
        if (is24HourPattern(pattern) == is24Hour) {
            return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale)
        }
        val adjusted = if (is24Hour) to24Hour(pattern) else to12Hour(pattern)
        return DateTimeFormatter.ofPattern(adjusted, locale)
    }

    private fun is24HourPattern(pattern: String): Boolean = pattern.contains('H') && !pattern.contains('h')

    private fun to24Hour(pattern: String): String = pattern
        .replace("\u202Fa", "")
        .replace(" a", "")
        .replace("a", "")
        .replace("h", "H")
        .trim()

    private fun to12Hour(pattern: String): String {
        val hours = pattern.replace("H", "h")
        return if (hours.contains('a')) hours else "$hours a"
    }
}
