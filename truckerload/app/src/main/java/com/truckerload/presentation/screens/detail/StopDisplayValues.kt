package com.truckerload.presentation.screens.detail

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
    val zone = timezone?.trim().orEmpty()
    val line = listOf(time, zone).filter { it.isNotEmpty() }.joinToString(" ")
    return line.ifBlank { fallback }
}
