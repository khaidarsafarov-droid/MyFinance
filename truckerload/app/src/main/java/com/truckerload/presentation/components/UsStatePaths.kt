package com.truckerload.presentation.components

import java.util.Locale

enum class USHeatLevel { HIGH, MEDIUM, LOW }

/** Рейтинг штата: хорошо / плохо / нейтрально / нет данных */
enum class StateRating { GOOD, BAD, NEUTRAL, LOW_DATA, NO_DATA }

data class USStateMetric(
    val code: String,
    val revenue: Double,
    val trips: Int,
    val level: USHeatLevel,
    val revenuePerMile: Double,
    val avgMilesPerTrip: Double,
    val rating: StateRating,
)

/** Известные коды штатов для отчётов (соответствуют GeoJSON). */
fun getUsStateCodes(): Set<String> = setOf(
    "AL", "AK", "AZ", "AR", "CA", "CO", "CT", "DE", "DC", "FL", "GA", "HI",
    "ID", "IL", "IN", "IA", "KS", "KY", "LA", "ME", "MD", "MA", "MI", "MN",
    "MS", "MO", "MT", "NE", "NV", "NH", "NJ", "NM", "NY", "NC", "ND", "OH",
    "OK", "OR", "PA", "RI", "SC", "SD", "TN", "TX", "UT", "VT", "VA", "WA",
    "WV", "WI", "WY", "PR",
)

/** Full state name for the map info panel. Language follows [locale]. */
@Suppress("MaxLineLength")
fun getStateDisplayName(code: String, locale: Locale = Locale.getDefault()): String = UsStateDisplayNames.get(code, locale)
