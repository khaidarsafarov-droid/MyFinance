package com.truckerload.presentation.screens.home

import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** Localized "September 2026" style label. Uses stand-alone month names (RU «Сентябрь», not genitive «Сентября»). */
internal fun formatHomeMonthLabel(month: Int, year: Int, locale: Locale = Locale.getDefault()): String {
    val name = standaloneMonthName(month, locale)
    return "$name $year"
}

@Suppress("MaxLineLength")
internal fun standaloneMonthName(month: Int, locale: Locale = Locale.getDefault(), style: TextStyle = TextStyle.FULL_STANDALONE): String {
    val monthIndex = month.coerceIn(1, Month.entries.size)
    val raw = Month.of(monthIndex).getDisplayName(style, locale)
    return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
        .replace(".", "")
}
