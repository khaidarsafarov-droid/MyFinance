package com.truckerload.domain.finance

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Period pills used by My numbers and Other expenses. */
enum class PeriodKind(val key: String) {
    WEEK("week"),
    TWELVE_WEEKS("12wk"),
    MONTH("month"),
    QUARTER("quarter"),
    YTD("ytd"),
    ALL("all"),
    ;

    companion object {
        fun fromKey(raw: String?): PeriodKind? = entries.firstOrNull { it.key == raw }
    }
}

/** Inclusive local-date window. */
data class DateWindow(val start: LocalDate, val end: LocalDate) {
    val startIso: String get() = start.toString()
    val endIso: String get() = end.toString()
    operator fun contains(iso: String?): Boolean {
        val day = FinanceDates.parseIso(iso) ?: return false
        return !day.isBefore(start) && !day.isAfter(end)
    }
    val dayCount: Long get() = ChronoUnit.DAYS.between(start, end) + 1
}

/** One chart / chip bucket: a week clipped to the period. */
data class WeekBucket(val weekStart: LocalDate, val weekEnd: LocalDate, val from: LocalDate, val to: LocalDate) {
    fun contains(iso: String?): Boolean {
        val day = FinanceDates.parseIso(iso) ?: return false
        return !day.isBefore(from) && !day.isAfter(to)
    }
}

/** Stepper windows, prior windows and buckets: one rule set for every surface. */
object FinancePeriods {
    private const val TWELVE_WEEK_DAYS = 83L
    private const val WEEK_DAYS = 7L
    private const val MONTHS_IN_QUARTER = 3L

    @Suppress("MaxLineLength")
    fun weekStart(day: LocalDate, weekStartDay: DayOfWeek): LocalDate = day.with(TemporalAdjusters.previousOrSame(weekStartDay))

    /**
     * Window for [kind] at stepper offset [k] (0 = current, -1 = previous) around [anchor].
     * [earliest]/[latest] are the record bounds used by [PeriodKind.ALL].
     */
    @Suppress("LongParameterList") // kind/anchor/k/week start + the record span for "All".
    fun window(
        kind: PeriodKind,
        anchor: LocalDate,
        k: Int,
        weekStartDay: DayOfWeek,
        earliest: LocalDate? = null,
        latest: LocalDate? = null,
    ): DateWindow {
        val ws = weekStart(anchor, weekStartDay)
        return when (kind) {
            PeriodKind.WEEK -> {
                val s = ws.plusWeeks(k.toLong())
                DateWindow(s, s.plusDays(WEEK_DAYS - 1))
            }

            PeriodKind.TWELVE_WEEKS -> {
                val e = ws.plusDays(WEEK_DAYS * k + WEEK_DAYS - 1)
                DateWindow(e.minusDays(TWELVE_WEEK_DAYS), e)
            }

            PeriodKind.MONTH -> {
                val s = anchor.withDayOfMonth(1).plusMonths(k.toLong())
                DateWindow(s, s.with(TemporalAdjusters.lastDayOfMonth()))
            }

            PeriodKind.QUARTER -> {
                val firstMonth = (anchor.monthValue - 1) / MONTHS_IN_QUARTER.toInt() * MONTHS_IN_QUARTER.toInt() + 1
                val q0 = LocalDate.of(anchor.year, firstMonth, 1)
                val s = q0.plusMonths(MONTHS_IN_QUARTER * k)
                DateWindow(s, s.plusMonths(2).with(TemporalAdjusters.lastDayOfMonth()))
            }

            PeriodKind.YTD -> {
                val y = anchor.year + k
                val s = LocalDate.of(y, 1, 1)
                if (k == 0) DateWindow(s, anchor) else DateWindow(s, LocalDate.of(y, DECEMBER, LAST_DAY_OF_DECEMBER))
            }

            PeriodKind.ALL -> {
                val s = earliest ?: anchor
                val e = if (latest != null && latest.isAfter(anchor)) latest else anchor
                DateWindow(minOf(s, e), e)
            }
        }
    }

    /** Prior window for the "vs prior" delta; null for [PeriodKind.ALL]. */
    fun prior(kind: PeriodKind, window: DateWindow): DateWindow? = when (kind) {
        PeriodKind.ALL -> null

        PeriodKind.WEEK, PeriodKind.TWELVE_WEEKS -> {
            val n = window.dayCount
            DateWindow(window.start.minusDays(n), window.start.minusDays(1))
        }

        PeriodKind.MONTH -> {
            val ps = window.start.minusMonths(1)
            DateWindow(ps, ps.with(TemporalAdjusters.lastDayOfMonth()))
        }

        PeriodKind.QUARTER -> {
            val ps = window.start.minusMonths(MONTHS_IN_QUARTER)
            DateWindow(ps, ps.plusMonths(2).with(TemporalAdjusters.lastDayOfMonth()))
        }

        PeriodKind.YTD -> {
            val py = window.start.year - 1
            val e = window.end
            val pe = runCatching { LocalDate.of(py, e.monthValue, e.dayOfMonth) }
                .getOrElse { LocalDate.of(py, e.monthValue, FEB_28) }
            DateWindow(LocalDate.of(py, 1, 1), pe)
        }
    }

    /** Weeks covering [window], each clipped to it; every day is in exactly one bucket. */
    fun weekBuckets(window: DateWindow, weekStartDay: DayOfWeek): List<WeekBucket> {
        val out = mutableListOf<WeekBucket>()
        var cur = weekStart(window.start, weekStartDay)
        while (!cur.isAfter(window.end)) {
            val we = cur.plusDays(WEEK_DAYS - 1)
            out += WeekBucket(cur, we, maxOf(cur, window.start), minOf(we, window.end))
            cur = cur.plusDays(WEEK_DAYS)
        }
        return out
    }

    /** Day buckets (Week view). */
    fun dayBuckets(window: DateWindow): List<WeekBucket> = generateSequence(window.start) { it.plusDays(1) }
        .takeWhile { !it.isAfter(window.end) }
        .map { WeekBucket(it, it, it, it) }
        .toList()

    /** Month buckets (All view), clipped to [window]. */
    fun monthBuckets(window: DateWindow): List<WeekBucket> {
        val out = mutableListOf<WeekBucket>()
        var cur = window.start.withDayOfMonth(1)
        while (!cur.isAfter(window.end)) {
            val me = cur.with(TemporalAdjusters.lastDayOfMonth())
            out += WeekBucket(cur, me, maxOf(cur, window.start), minOf(me, window.end))
            cur = cur.plusMonths(1)
        }
        return out
    }

    /** Chart buckets per spec: Week = days, All = months, else weeks. */
    fun chartBuckets(kind: PeriodKind, window: DateWindow, weekStartDay: DayOfWeek): List<WeekBucket> = when (kind) {
        PeriodKind.WEEK -> dayBuckets(window)
        PeriodKind.ALL -> monthBuckets(window)
        else -> weekBuckets(window, weekStartDay)
    }
}

private const val DECEMBER = 12
private const val LAST_DAY_OF_DECEMBER = 31
private const val FEB_28 = 28
