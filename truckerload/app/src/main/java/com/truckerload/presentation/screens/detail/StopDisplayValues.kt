package com.truckerload.presentation.screens.detail

import com.truckerload.domain.model.StopType
import com.truckerload.utils.shortUsTimeZoneLabel
import java.util.Locale

/** Replaces a blank timeline field with a localized "not specified" fallback. */
@Suppress("MaxLineLength")
internal fun stopDisplayOrUnspecified(value: String?, fallback: String): String = value?.trim().orEmpty().ifBlank { fallback }

internal fun stopCityLine(city: String?, state: String?, zip: String?, fallback: String): String {
    val cityState = listOf(city, state)
        .map { it?.trim().orEmpty() }
        .filter { it.isNotEmpty() }
        .joinToString(", ")
    val zipPart = zip?.trim().orEmpty()
    val line = when {
        cityState.isEmpty() -> zipPart
        zipPart.isEmpty() -> cityState
        else -> "$cityState $zipPart"
    }
    return line.ifBlank { fallback }
}

internal fun stopScheduleLine(scheduledTime: String?, timezone: String?, fallback: String): String {
    val time = scheduledTime?.trim().orEmpty()
    val zone = shortUsTimeZoneLabel(timezone)
    val line = listOf(time, zone).filter { it.isNotEmpty() }.joinToString(" ")
    return line.ifBlank { fallback }
}

/** "PU1" / "PU #1" under the "PU #1" heading is the same stop, not a second reference. */
internal fun isDuplicateStopCode(type: StopType, stopNumber: Int, puNumber: String?): Boolean {
    val compact = puNumber?.trim().orEmpty()
        .uppercase(Locale.US)
        .filter { it.isLetterOrDigit() }
    val head = if (type == StopType.PU) "PU" else "DEL"
    return compact.isNotEmpty() && compact == "$head$stopNumber"
}

/** "Dallas, TX" directly above "Dallas, TX 75201" repeats the city line. */
internal fun addressRepeatsCityLine(fullAddress: String?, cityLine: String): Boolean {
    val address = fullAddress?.trim()?.replace(WHITESPACE, " ").orEmpty()
    val city = cityLine.trim().replace(WHITESPACE, " ")
    if (address.isEmpty() || city.isEmpty()) return false
    val same = address.equals(city, ignoreCase = true)
    val prefix = city.length > address.length &&
        city.startsWith(address, ignoreCase = true) &&
        city[address.length].isWhitespace()
    return same || prefix
}

/**
 * Street part of [fullAddress] for the first address line (GB-137 area 2 #4): a trailing
 * ", Garner, NC 27529" (or ", Garner, NC") that the city line already shows is cut off.
 * Null when the whole address is the city line.
 */
internal fun stopStreetLine(fullAddress: String?, cityLine: String): String? {
    val address = fullAddress?.trim()?.replace(WHITESPACE, " ").orEmpty()
    val city = cityLine.trim().replace(WHITESPACE, " ")
    val cityState = city.substringBeforeLast(' ').takeIf { city.lastOrNull()?.isDigit() == true && ' ' in city }
    val suffix = listOfNotNull(city, cityState)
        .filter { it.isNotEmpty() }
        .map { ", $it" }
        .firstOrNull { address.endsWith(it, ignoreCase = true) && address.length > it.length }
    val street = if (suffix == null) address else address.dropLast(suffix.length).trimEnd(',', ' ')
    return street.takeUnless { it.isEmpty() || addressRepeatsCityLine(fullAddress, cityLine) }
}

private val WHITESPACE = Regex("\\s+")
