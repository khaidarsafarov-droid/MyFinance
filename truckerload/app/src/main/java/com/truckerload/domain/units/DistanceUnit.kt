package com.truckerload.domain.units

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What the driver sees. Journal rows stay in miles and US gallons.
 * An explicit saved choice always wins. With no choice, French starts on kilometers
 * and every other language starts on miles. Language changes never overwrite a saved choice.
 */
enum class DistanceUnit {
    MILES,
    KILOMETERS,
    ;

    val isMetric: Boolean get() = this == KILOMETERS

    val storageTag: String get() = if (isMetric) TAG_KILOMETERS else TAG_MILES

    companion object {
        const val TAG_MILES = "mi"
        const val TAG_KILOMETERS = "km"

        fun fromStored(raw: String?): DistanceUnit? = when (raw?.trim()?.lowercase()) {
            TAG_MILES -> MILES
            TAG_KILOMETERS -> KILOMETERS
            else -> null
        }
    }
}

object DistanceUnitPolicy {
    fun resolve(explicit: DistanceUnit?, languageCode: String?): DistanceUnit {
        explicit?.let { return it }
        val language = languageCode.orEmpty()
            .lowercase()
            .substringBefore('-')
            .substringBefore('_')
            .trim()
        return if (language == "fr") DistanceUnit.KILOMETERS else DistanceUnit.MILES
    }
}

/**
 * Process-wide display system. Hydrated at launch and when Settings changes.
 * [current] is the observable the UI collects. [install] writes it before any
 * DataStore emit so a settings recomposition cannot paint the previous unit.
 */
object DisplayUnits {
    private val unit = MutableStateFlow(DistanceUnit.MILES)

    val current: StateFlow<DistanceUnit> = unit.asStateFlow()

    val isMetric: Boolean get() = unit.value.isMetric

    fun install(unit: DistanceUnit) {
        this.unit.value = unit
    }
}
