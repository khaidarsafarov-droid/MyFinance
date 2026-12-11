@file:Suppress("MaxLineLength")

package com.truckerload.domain.ratemap

/** Which state a load counts for: pickup (outbound) or delivery (inbound). */
enum class RateMapDirection(val key: String) {
    OUTBOUND("outbound"),
    INBOUND("inbound"),
    ;

    companion object {
        fun fromKey(raw: String?): RateMapDirection = entries.firstOrNull { it.key == raw?.trim()?.lowercase() } ?: OUTBOUND
    }
}

/** Calendar period of the map; default [MONTH]. */
enum class RateMapPeriod(val key: String) {
    WEEK("week"),
    MONTH("month"),
    QUARTER("quarter"),
    YTD("ytd"),
    ALL("all"),
    ;

    companion object {
        fun fromKey(raw: String?): RateMapPeriod = entries.firstOrNull { it.key == raw?.trim()?.lowercase() } ?: MONTH
    }
}

/** $/mi basis: all miles (loaded + deadhead, matches My numbers RPM) or loaded only. */
enum class RateMapMilesBasis(val key: String) {
    ALL_MILES("all_miles"),
    LOADED_ONLY("loaded_only"),
    ;

    companion object {
        fun fromKey(raw: String?): RateMapMilesBasis = entries.firstOrNull { it.key == raw?.trim()?.lowercase() } ?: ALL_MILES
    }
}

/** Saved Rate map choices (per user; in the backup as `rateMapPrefs`). */
data class RateMapPrefs(
    val direction: RateMapDirection = RateMapDirection.OUTBOUND,
    val period: RateMapPeriod = RateMapPeriod.MONTH,
    val milesBasis: RateMapMilesBasis = RateMapMilesBasis.ALL_MILES,
    val selectedState: String? = null,
)
