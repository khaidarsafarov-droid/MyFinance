package com.truckerload.utils

import java.util.Locale
import java.util.TimeZone

/**
 * US trucking zones. Abbreviations and IANA ids both become a real zone id,
 * and the detail screen prints the short label drivers expect (ET/CT/MT/PT).
 */
internal fun ianaUsZone(raw: String?): String? {
    val token = raw?.trim().orEmpty()
    if (token.isEmpty()) return null
    val mapped = ABBREV_TO_IANA[token.uppercase(Locale.US)] ?: token
    val zone = TimeZone.getTimeZone(mapped)
    val known = zone.id.equals(mapped, ignoreCase = true) || isUtcAlias(mapped)
    return if (known) zone.id else null
}

/** Short cabin label. Unknown text is left as the driver saved it. */
internal fun shortUsTimeZoneLabel(raw: String?): String {
    val token = raw?.trim().orEmpty()
    val abbrev = ABBREV_TO_LABEL[token.uppercase(Locale.US)]
    val fromIana = ianaUsZone(token)?.let { IANA_TO_LABEL[it] }
    return abbrev ?: fromIana ?: token
}

private fun isUtcAlias(mapped: String): Boolean {
    val utc = mapped.equals("UTC", ignoreCase = true)
    val gmt = mapped.equals("GMT", ignoreCase = true)
    return utc || gmt
}

private val ABBREV_TO_IANA = mapOf(
    "ET" to "America/New_York",
    "EST" to "America/New_York",
    "EDT" to "America/New_York",
    "CT" to "America/Chicago",
    "CST" to "America/Chicago",
    "CDT" to "America/Chicago",
    "MT" to "America/Denver",
    "MST" to "America/Denver",
    "MDT" to "America/Denver",
    "PT" to "America/Los_Angeles",
    "PST" to "America/Los_Angeles",
    "PDT" to "America/Los_Angeles",
)

private val ABBREV_TO_LABEL = mapOf(
    "ET" to "ET",
    "EST" to "ET",
    "EDT" to "ET",
    "CT" to "CT",
    "CST" to "CT",
    "CDT" to "CT",
    "MT" to "MT",
    "MST" to "MT",
    "MDT" to "MT",
    "PT" to "PT",
    "PST" to "PT",
    "PDT" to "PT",
)

private val IANA_TO_LABEL = mapOf(
    "America/New_York" to "ET",
    "America/Detroit" to "ET",
    "America/Kentucky/Louisville" to "ET",
    "America/Indiana/Indianapolis" to "ET",
    "US/Eastern" to "ET",
    "America/Chicago" to "CT",
    "America/Indiana/Knox" to "CT",
    "America/Menominee" to "CT",
    "US/Central" to "CT",
    "America/Denver" to "MT",
    "America/Boise" to "MT",
    "America/Phoenix" to "MT",
    "US/Mountain" to "MT",
    "America/Los_Angeles" to "PT",
    "US/Pacific" to "PT",
)
