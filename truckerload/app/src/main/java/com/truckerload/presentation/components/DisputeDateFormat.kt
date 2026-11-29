package com.truckerload.presentation.components

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private const val ISO_DATE_PREFIX_LEN = 10

/** Formats a stored ISO date (yyyy-MM-dd or ISO-8601 prefix) for the dispute date field. */
internal fun formatDisputeDate(iso: String, locale: Locale): String {
    if (iso.isBlank()) return ""
    val date = runCatching { LocalDate.parse(iso.take(ISO_DATE_PREFIX_LEN)) }.getOrNull()
    return date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
        ?: iso
}
