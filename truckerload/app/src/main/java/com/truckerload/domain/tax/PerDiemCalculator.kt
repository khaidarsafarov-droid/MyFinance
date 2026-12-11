package com.truckerload.domain.tax

import com.truckerload.domain.goal.WeeklyDayAllocation
import com.truckerload.domain.model.Load
import java.time.LocalDate

/**
 * IRS-style trucker per-diem estimate. Days are the same on-road windows as the
 * weekly goal (see [TaxEngine.perDiemDays]): every load that overlaps the year counts,
 * whatever week-year its paycheck belongs to.
 *
 * Rate is per DATE ([TaxEngine.perDiemRateCents]): $69 before Oct 1 2024, [DAILY_RATE] $80 from then
 * (Notices 2023-68, 2024-68). DOT hours-of-service drivers deduct [DEDUCTIBLE_SHARE] of it.
 */
object PerDiemCalculator {
    const val DAILY_RATE: Double = 80.0
    const val DEDUCTIBLE_SHARE: Double = 0.8

    /** Unique YYYY-MM-DD dates covered by [loads] that fall in [year]. */
    fun uniqueOnDutyDates(loads: List<Load>, year: Int, today: LocalDate = LocalDate.now()): Set<String> {
        val intervals = loads.mapNotNull { load ->
            val dates = WeeklyDayAllocation.loadActiveDates(load)
            val start = dates.firstOrNull() ?: return@mapNotNull null
            TaxEngine.DutyInterval(start, dates.lastOrNull() ?: start)
        }
        return TaxEngine.perDiemDays(intervals, year, today).mapTo(HashSet()) { it.toString() }
    }

    /** Full IRS rate (cents) for one YYYY-MM-DD date. */
    fun rateCents(isoDate: String): Long = TaxEngine.perDiemRateCents(LocalDate.parse(isoDate))

    /** Deductible (80%) cents for one YYYY-MM-DD date. */
    fun deductibleCents(isoDate: String): Long = TaxEngine.perDiemDeductibleCents(LocalDate.parse(isoDate))

    fun totals(isoDates: Collection<String>): TaxEngine.PerDiemTotals {
        val dates = isoDates.map(LocalDate::parse)
        return TaxEngine.perDiemTotals(dates)
    }

    fun dayCount(loads: List<Load>, year: Int): Int = uniqueOnDutyDates(loads, year).size

    fun amount(dayCount: Int): Double = dayCount * DAILY_RATE

    fun amount(loads: List<Load>, year: Int): Double = amount(dayCount(loads, year))

    /** Part of the per diem a DOT-regulated driver can deduct (80% meal limit). */
    fun deductibleAmount(dayCount: Int): Double =
        kotlin.math.round(amount(dayCount) * DEDUCTIBLE_SHARE * CENTS_PER_DOLLAR) / CENTS_PER_DOLLAR

    private const val CENTS_PER_DOLLAR = 100.0
}
