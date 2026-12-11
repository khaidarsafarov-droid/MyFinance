@file:Suppress("MaxLineLength")

package com.truckerload.presentation.screens.map

import com.truckerload.domain.crowd.CrowdRpmMapper
import com.truckerload.domain.finance.DateWindow
import com.truckerload.domain.finance.FinanceDates
import com.truckerload.domain.model.Load
import com.truckerload.domain.ratemap.RateMapEngine
import com.truckerload.domain.ratemap.RateMapLoad
import com.truckerload.domain.ratemap.RateMapMilesBasis
import com.truckerload.domain.ratemap.RateMapPeriod
import com.truckerload.domain.ratemap.RateMapPrefs
import com.truckerload.domain.ratemap.RateMapRating
import com.truckerload.domain.ratemap.RateMapResult
import com.truckerload.domain.ratemap.RateMapStateStat
import com.truckerload.presentation.components.StateRating
import com.truckerload.presentation.components.USHeatLevel
import com.truckerload.presentation.components.USStateMetric
import java.time.DayOfWeek
import java.time.LocalDate

/** Two-letter states of a load, from its pickup (A) and delivery (B) addresses. */
internal object StateOfLoad {
    fun origin(load: Load): String? = CrowdRpmMapper.originState(load)

    fun dest(load: Load): String? = CrowdRpmMapper.destState(load)
}

/** What the Rate map shows for one set of loads and prefs. */
data class RateMapView(
    val period: RateMapPeriod,
    /** Saved / tapped period was empty, so the map opened on [period] instead. */
    val widenedFrom: RateMapPeriod?,
    val window: DateWindow?,
    /** Saved selected state when it has trips in this period; else null. */
    val selectedCode: String?,
    val result: RateMapResult,
    val metrics: List<USStateMetric>,
    val recent: List<RateMapLoad>,
) {
    companion object {
        val EMPTY = RateMapView(RateMapPeriod.MONTH, null, null, null, RateMapResult.EMPTY, emptyList(), emptyList())

        private const val CENTS = 100.0

        fun build(
            loads: List<RateMapLoad>,
            prefs: RateMapPrefs,
            userPicked: Boolean,
            today: LocalDate,
            weekStart: DayOfWeek,
        ): RateMapView {
            val dates = loads.mapNotNull { FinanceDates.parseIso(it.businessDate) }
            val earliest = dates.minOrNull()
            val latest = dates.maxOrNull()
            fun windowOf(p: RateMapPeriod) = RateMapEngine.window(p, today, weekStart, earliest, latest)
            val period = if (userPicked) {
                prefs.period
            } else {
                RateMapEngine.choosePeriod(prefs.period) { RateMapEngine.mappedCount(loads, prefs.direction, windowOf(it)) }
            }
            val window = windowOf(period)
            val result = RateMapEngine.compute(loads, prefs.direction, prefs.milesBasis, window)
            val selected = prefs.selectedState?.takeIf { result.state(it) != null }
            return RateMapView(
                period = period,
                widenedFrom = prefs.period.takeIf { it != period },
                window = window,
                selectedCode = selected,
                result = result,
                metrics = result.states.map { it.toMetric(prefs.milesBasis) },
                recent = selected?.let { RateMapEngine.recent(loads, prefs.direction, window, it) }.orEmpty(),
            )
        }

        private fun RateMapStateStat.toMetric(basis: RateMapMilesBasis): USStateMetric {
            val rpm = if (basis == RateMapMilesBasis.ALL_MILES) allMilesRpmCents else loadedRpmCents
            return USStateMetric(
                code = code,
                revenue = rateCents / CENTS,
                trips = trips,
                level = USHeatLevel.MEDIUM,
                revenuePerMile = (rpm ?: 0L) / CENTS,
                avgMilesPerTrip = if (trips > 0) (loadedMiles + deadheadMiles) / trips else 0.0,
                rating = when (rating) {
                    RateMapRating.ABOVE -> StateRating.GOOD
                    RateMapRating.BELOW -> StateRating.BAD
                    RateMapRating.AVERAGE -> StateRating.NEUTRAL
                    RateMapRating.LOW_DATA -> StateRating.LOW_DATA
                },
            )
        }
    }
}
