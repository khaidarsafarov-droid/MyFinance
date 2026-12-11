@file:Suppress("MaxLineLength")

package com.truckerload.domain.ratemap

import com.truckerload.domain.finance.DateWindow
import com.truckerload.domain.finance.FinanceMath
import com.truckerload.domain.finance.FinancePeriods
import com.truckerload.domain.finance.PeriodKind
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

/** One load as the Rate map sees it; [businessDate] = delivery date, else load date (same as My numbers). */
data class RateMapLoad(
    val id: String,
    val businessDate: String,
    val originState: String?,
    val destState: String?,
    val rateCents: Long,
    val loadedMiles: Double,
    val deadheadMiles: Double = 0.0,
)

enum class RateMapRating(val key: String) { ABOVE("above"), AVERAGE("average"), BELOW("below"), LOW_DATA("low_data") }

data class RateMapStateStat(
    val code: String,
    val trips: Int,
    val rateCents: Long,
    val loadedMiles: Double,
    val deadheadMiles: Double,
    val allMilesRpmCents: Long?,
    val loadedRpmCents: Long?,
    val rating: RateMapRating,
    /** Basis $/mi vs the driver's own period average, whole percent (half away from zero). */
    val deltaPercent: Int,
)

data class RateMapResult(
    val tripCount: Int,
    /** Loads in the period whose state for this direction is not a US state (cross-border or unknown). */
    val excludedCount: Int,
    val rateCents: Long,
    val loadedMiles: Double,
    val deadheadMiles: Double,
    val allMilesRpmCents: Long?,
    val loadedRpmCents: Long?,
    /** Driver's period $/mi in the chosen miles basis; the ±7% coloring compares against it. */
    val averageRpmCents: Long?,
    val states: List<RateMapStateStat>,
) {
    fun state(code: String?): RateMapStateStat? = states.firstOrNull { it.code == code }

    companion object {
        val EMPTY = RateMapResult(0, 0, 0L, 0.0, 0.0, null, null, null, emptyList())
    }
}

/** Shared with iOS; cases in `rate_map_vectors_v1.json`. Pure: no Android, no clock. */
object RateMapEngine {
    const val MIN_TRIPS = 3
    private const val PERCENT = 100L
    private const val ABOVE_PERCENT = 107L
    private const val BELOW_PERCENT = 93L

    /** 50 states, DC and PR (the map polygons). Anything else is cross-border / unknown. */
    val US_STATE_CODES: Set<String> = setOf(
        "AL", "AK", "AZ", "AR", "CA", "CO", "CT", "DE", "DC", "FL", "GA", "HI", "ID", "IL", "IN", "IA", "KS",
        "KY", "LA", "ME", "MD", "MA", "MI", "MN", "MS", "MO", "MT", "NE", "NV", "NH", "NJ", "NM", "NY", "NC",
        "ND", "OH", "OK", "OR", "PA", "RI", "SC", "SD", "TN", "TX", "UT", "VT", "VA", "WA", "WV", "WI", "WY", "PR",
    )

    /** Auto-widen order (the period chips, left to right). */
    val WIDEN_ORDER: List<RateMapPeriod> = listOf(
        RateMapPeriod.WEEK,
        RateMapPeriod.MONTH,
        RateMapPeriod.QUARTER,
        RateMapPeriod.YTD,
        RateMapPeriod.ALL,
    )

    fun normalizeState(raw: String?): String? = raw?.trim()?.uppercase(Locale.US)?.takeIf { it in US_STATE_CODES }

    fun stateOf(load: RateMapLoad, direction: RateMapDirection): String? = normalizeState(
        if (direction == RateMapDirection.OUTBOUND) load.originState else load.destState,
    )

    /** Loads counted for $/mi in [window]: positive rate and loaded miles. */
    fun inWindow(loads: List<RateMapLoad>, window: DateWindow): List<RateMapLoad> =
        loads.filter { it.businessDate in window && it.rateCents > 0L && it.loadedMiles > 0.0 }

    /** Loads that land on a state polygon for [direction]. */
    fun mappedCount(loads: List<RateMapLoad>, direction: RateMapDirection, window: DateWindow): Int =
        inWindow(loads, window).count { stateOf(it, direction) != null }

    fun compute(loads: List<RateMapLoad>, direction: RateMapDirection, basis: RateMapMilesBasis, window: DateWindow): RateMapResult {
        val inPeriod = inWindow(loads, window)
        val byState = inPeriod.mapNotNull { load -> stateOf(load, direction)?.let { it to load } }
            .groupBy({ it.first }, { it.second })
        val mapped = byState.values.flatten()
        val rate = mapped.sumOf { it.rateCents }
        val loaded = mapped.sumOf { it.loadedMiles }
        val deadhead = mapped.sumOf { it.deadheadMiles }
        val allRpm = FinanceMath.perMileCents(rate, loaded + deadhead)
        val loadedRpm = FinanceMath.perMileCents(rate, loaded)
        val average = if (basis == RateMapMilesBasis.ALL_MILES) allRpm else loadedRpm
        val states = byState.map { (code, list) -> stateStat(code, list, basis, average) }
            .sortedWith(compareByDescending<RateMapStateStat> { it.trips }.thenByDescending { it.rateCents }.thenBy { it.code })
        return RateMapResult(
            tripCount = mapped.size,
            excludedCount = inPeriod.size - mapped.size,
            rateCents = rate,
            loadedMiles = loaded,
            deadheadMiles = deadhead,
            allMilesRpmCents = allRpm,
            loadedRpmCents = loadedRpm,
            averageRpmCents = average,
            states = states,
        )
    }

    private fun stateStat(code: String, list: List<RateMapLoad>, basis: RateMapMilesBasis, average: Long?): RateMapStateStat {
        val rate = list.sumOf { it.rateCents }
        val loaded = list.sumOf { it.loadedMiles }
        val deadhead = list.sumOf { it.deadheadMiles }
        val all = FinanceMath.perMileCents(rate, loaded + deadhead)
        val loadedRpm = FinanceMath.perMileCents(rate, loaded)
        val own = if (basis == RateMapMilesBasis.ALL_MILES) all else loadedRpm
        return RateMapStateStat(
            code = code,
            trips = list.size,
            rateCents = rate,
            loadedMiles = loaded,
            deadheadMiles = deadhead,
            allMilesRpmCents = all,
            loadedRpmCents = loadedRpm,
            rating = rating(list.size, own, average),
            deltaPercent = if (own != null && average != null && average != 0L) {
                FinanceMath.divHalfAway((own - average) * PERCENT, average).toInt()
            } else {
                0
            },
        )
    }

    /** ±7% of the driver's own average, only with at least [MIN_TRIPS] trips. */
    fun rating(trips: Int, stateRpmCents: Long?, averageRpmCents: Long?): RateMapRating = when {
        trips < MIN_TRIPS -> RateMapRating.LOW_DATA
        stateRpmCents == null || averageRpmCents == null || averageRpmCents == 0L -> RateMapRating.AVERAGE
        stateRpmCents * PERCENT >= averageRpmCents * ABOVE_PERCENT -> RateMapRating.ABOVE
        stateRpmCents * PERCENT <= averageRpmCents * BELOW_PERCENT -> RateMapRating.BELOW
        else -> RateMapRating.AVERAGE
    }

    /** First period at or after [requested] (in [WIDEN_ORDER]) with mapped trips; else [requested]. */
    fun choosePeriod(requested: RateMapPeriod, mappedTrips: (RateMapPeriod) -> Int): RateMapPeriod =
        WIDEN_ORDER.drop(WIDEN_ORDER.indexOf(requested)).firstOrNull { mappedTrips(it) > 0 } ?: requested

    /** Calendar window identical to My numbers for the same period. */
    fun window(
        period: RateMapPeriod,
        today: LocalDate,
        weekStartDay: DayOfWeek,
        earliest: LocalDate? = null,
        latest: LocalDate? = null,
    ): DateWindow = FinancePeriods.window(period.kind, today, 0, weekStartDay, earliest, latest)

    /** Most recent loads of [code] for the selected-state card. */
    fun recent(
        loads: List<RateMapLoad>,
        direction: RateMapDirection,
        window: DateWindow,
        code: String,
        limit: Int = RECENT_LIMIT,
    ): List<RateMapLoad> = inWindow(loads, window)
        .filter { stateOf(it, direction) == code }
        .sortedWith(compareByDescending<RateMapLoad> { it.businessDate }.thenBy { it.id })
        .take(limit)

    private const val RECENT_LIMIT = 12
}

val RateMapPeriod.kind: PeriodKind
    get() = when (this) {
        RateMapPeriod.WEEK -> PeriodKind.WEEK
        RateMapPeriod.MONTH -> PeriodKind.MONTH
        RateMapPeriod.QUARTER -> PeriodKind.QUARTER
        RateMapPeriod.YTD -> PeriodKind.YTD
        RateMapPeriod.ALL -> PeriodKind.ALL
    }
