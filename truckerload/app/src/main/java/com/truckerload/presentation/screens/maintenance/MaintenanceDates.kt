package com.truckerload.presentation.screens.maintenance

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private const val ISO_DATE_LENGTH = 10

/** ISO `YYYY-MM-DD` shown as a medium local date. Broken text is returned as typed. */
internal fun formatMaintenanceDate(iso: String?, locale: Locale): String {
    val text = iso?.trim()?.take(ISO_DATE_LENGTH).orEmpty()
    val date = if (text.length < ISO_DATE_LENGTH) null else runCatching { LocalDate.parse(text) }.getOrNull()
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    return if (date == null) iso.orEmpty() else formatter.format(date)
}

internal fun formatMaintenanceInstant(millis: Long?, locale: Locale, zone: ZoneId = ZoneId.systemDefault()): String {
    if (millis == null || millis <= 0L) return ""
    val date = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    return formatter.format(date)
}
