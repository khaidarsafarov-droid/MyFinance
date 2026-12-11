package com.truckerload.domain.finance

import java.time.DayOfWeek
import java.time.LocalDate

/** One chart bucket with its values; X labels and values come from this single list. */
data class NumbersBucket(val bucket: WeekBucket, val grossCents: Long, val netCents: Long, val loadIds: List<String>)

/** Weekday chart point by delivery date. */
data class WeekdayPoint(val day: DayOfWeek, val totalCents: Long, val activeDays: Int, val loadCount: Int) {
    /** Average per active day (a day with at least one delivered load). */
    val avgPerActiveDayCents: Long
        get() = if (activeDays > 0) FinanceMath.divHalfAway(totalCents, activeDays.toLong()) else 0L
}

/** Everything the My numbers screen shows for one period. */
data class MyNumbersView(
    val kind: PeriodKind,
    val window: DateWindow,
    val prior: DateWindow?,
    val totals: PeriodTotals,
    val kpis: PeriodKpis,
    val priorNetCents: Long?,
    val deltaTenthsPercent: Long?,
    val buckets: List<NumbersBucket>,
    val bestBucket: NumbersBucket?,
    val weekdays: List<WeekdayPoint>,
    /** No loads, fuel or paychecks at all: one "Your numbers will build automatically" card. */
    val isEmpty: Boolean,
) {
    /** Hero shows net only when the period has a fuel, expense or maintenance record. */
    val showNet: Boolean get() = totals.hasCostRecords
}

/** Pure assembly of [MyNumbersView] from [FinanceRecords] (shared rules with iOS). */
object MyNumbers {
    private const val DAYS_IN_WEEK = 7

    @Suppress("MaxLineLength")
    fun view(records: FinanceRecords, kind: PeriodKind, offset: Int, today: LocalDate, weekStartDay: DayOfWeek): MyNumbersView {
        val dates = records.allDates().mapNotNull(FinanceDates::parseIso)
        val window = FinancePeriods.window(kind, today, offset, weekStartDay, dates.minOrNull(), dates.maxOrNull())
        val prior = FinancePeriods.prior(kind, window)
        val totals = FinanceMetrics.totals(records, window)
        val chart = FinancePeriods.chartBuckets(kind, window, weekStartDay)
        val kpis = FinanceMetrics.kpis(records, window, chart)
        val priorNet = prior?.let { FinanceMetrics.totals(records, it).estOperatingNetCents }
        val buckets = chart.map { b ->
            val inBucket = records.loads.filter { b.contains(it.businessDate) }
            NumbersBucket(
                bucket = b,
                grossCents = inBucket.sumOf { it.rateCents },
                netCents = FinanceMetrics.totals(records, DateWindow(b.from, b.to)).estOperatingNetCents,
                loadIds = inBucket.map { it.id },
            )
        }
        return MyNumbersView(
            kind = kind,
            window = window,
            prior = prior,
            totals = totals,
            kpis = kpis,
            priorNetCents = priorNet,
            deltaTenthsPercent = FinanceMetrics.deltaTenthsPercent(totals.estOperatingNetCents, priorNet)
                .takeUnless { kind == PeriodKind.ALL },
            buckets = buckets,
            bestBucket = buckets.filter { it.loadIds.isNotEmpty() }.maxByOrNull { it.grossCents },
            weekdays = weekdays(records, window, weekStartDay),
            isEmpty = records.loads.isEmpty() && records.fuel.isEmpty() && records.paychecks.isEmpty(),
        )
    }

    /** Gross by delivery weekday, in week-start order. */
    fun weekdays(records: FinanceRecords, window: DateWindow, weekStartDay: DayOfWeek): List<WeekdayPoint> {
        val loads = records.loads.filter { it.businessDate in window }
        val byDay = loads.groupBy { FinanceDates.parseIso(it.businessDate)?.dayOfWeek }
        return (0 until DAYS_IN_WEEK).map { i ->
            val day = weekStartDay.plus(i.toLong())
            val rows = byDay[day].orEmpty()
            WeekdayPoint(
                day = day,
                totalCents = rows.sumOf { it.rateCents },
                activeDays = rows.map { it.businessDate }.distinct().size,
                loadCount = rows.size,
            )
        }
    }
}

/** Y-axis scale with 4 round intervals (5 ticks); never below $0 unless a value is negative. */
data class ChartScale(val min: Double, val max: Double, val step: Double) {
    companion object {
        private const val INTERVALS = 4
        private const val DECIMAL_BASE = 10.0
        private val NICE = doubleArrayOf(1.0, 2.0, 2.5, 5.0, 10.0)

        fun of(values: List<Double>): ChartScale {
            val hi = values.maxOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val lo = values.minOrNull()?.coerceAtMost(0.0) ?: 0.0
            val span = (hi - lo).takeIf { it > 0.0 } ?: 1.0
            val step = niceStep(span / INTERVALS)
            val min = if (lo < 0.0) kotlin.math.floor(lo / step) * step else 0.0
            var max = kotlin.math.ceil(hi / step) * step
            if (max <= min) max = min + step * INTERVALS
            return ChartScale(min, max, step)
        }

        private fun niceStep(raw: Double): Double {
            val exp = kotlin.math.floor(kotlin.math.log10(raw))
            val base = Math.pow(DECIMAL_BASE, exp)
            val f = raw / base
            return (NICE.firstOrNull { it >= f } ?: NICE.last()) * base
        }
    }
}
