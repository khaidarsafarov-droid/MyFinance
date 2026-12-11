@file:Suppress("MagicNumber", "ReturnCount", "MaxLineLength")

package com.truckerload.domain.parser

import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** Relay `Fri, Nov 27, 10:45 AM` / `Dec 23 07:30`: a month-name date without a year, resolved to the year closest to the reference time. */
internal object YearlessTextDate {
    private const val MONTH_NAME =
        "(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|" +
            "sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"
    private val monthDay = Regex("""(?i)\b$MONTH_NAME\.?\s+(\d{1,2})\b(?![:\d])""")
    private val dayMonth = Regex("""(?i)\b(\d{1,2})\s+$MONTH_NAME\b\.?""")

    fun resolve(text: String, monthMap: Map<String, Int>, referenceMillis: Long): String {
        val md = monthDay.find(text)?.let { monthMap[it.groupValues[1].lowercase(Locale.US)] to it.groupValues[2] }
        val dm = dayMonth.find(text)?.let { monthMap[it.groupValues[2].lowercase(Locale.US)] to it.groupValues[1] }
        val (month, dayText) = md ?: dm ?: return ""
        val day = dayText.toIntOrNull() ?: return ""
        if (month == null || day !in 1..31) return ""
        val year = com.truckerload.utils.LoadDateRepair.resolveRelayYear(month, day, referenceMillis)
        CalendarDates.isoOrNull(year, month, day)?.let { return it }
        if (month == 2 && day == 29) {
            val anchor = Instant.ofEpochMilli(referenceMillis).atZone(ZoneId.of("UTC")).toLocalDate()
            CalendarDates.resolveYear(month, day, anchor)?.let { leap ->
                return CalendarDates.isoOrNull(leap.year, leap.monthValue, leap.dayOfMonth).orEmpty()
            }
        }
        return ""
    }
}
