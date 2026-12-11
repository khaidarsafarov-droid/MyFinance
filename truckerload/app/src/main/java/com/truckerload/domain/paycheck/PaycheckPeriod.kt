package com.truckerload.domain.paycheck

import com.truckerload.domain.model.Paycheck
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Period tabs on the Paycheck screen. YTD is the default. */
enum class PaycheckPeriod { YTD, MONTH, QUARTER, WEEK, ALL }

/** A reporting week (weekNumber of [year]). */
data class PaycheckWeekKey(val weekNumber: Int, val year: Int) : Comparable<PaycheckWeekKey> {
    override fun compareTo(other: PaycheckWeekKey): Int = compareValuesBy(this, other, { it.year }, { it.weekNumber })
}

/**
 * The selected tab plus where its ‹ › stepper points. [month] drives Month and Quarter;
 * [week] drives Week. YTD and All have no stepper.
 */
data class PaycheckPeriodSelection(val period: PaycheckPeriod, val month: YearMonth, val week: PaycheckWeekKey) {
    val quarter: Int get() = (month.monthValue - 1) / MONTHS_PER_QUARTER + 1
    val hasStepper: Boolean get() = period == PaycheckPeriod.MONTH ||
        period == PaycheckPeriod.QUARTER ||
        period == PaycheckPeriod.WEEK

    /** Moves Month by one month and Quarter by three; Week is shifted by the caller (week rules live in utils). */
    fun shiftMonths(delta: Int): PaycheckPeriodSelection = when (period) {
        PaycheckPeriod.MONTH -> copy(month = month.plusMonths(delta.toLong()))
        PaycheckPeriod.QUARTER -> copy(month = firstMonthOfQuarter().plusMonths(delta.toLong() * MONTHS_PER_QUARTER))
        else -> this
    }

    /** ‹ › never go past the current period ([nowMonth] / [nowWeek]). */
    fun canStepForward(nowMonth: YearMonth, nowWeek: PaycheckWeekKey): Boolean = when (period) {
        PaycheckPeriod.MONTH -> month < nowMonth
        PaycheckPeriod.QUARTER -> firstMonthOfQuarter() < YearMonth.of(nowMonth.year, firstMonthOf(nowMonth))
        PaycheckPeriod.WEEK -> week < nowWeek
        else -> false
    }

    fun firstMonthOfQuarter(): YearMonth = YearMonth.of(month.year, (quarter - 1) * MONTHS_PER_QUARTER + 1)

    companion object {
        const val MONTHS_PER_QUARTER = 3

        private fun firstMonthOf(month: YearMonth): Int {
            val quarterIndex = (month.monthValue - 1) / MONTHS_PER_QUARTER
            return quarterIndex * MONTHS_PER_QUARTER + 1
        }
    }
}

/**
 * Which paychecks belong to a period. Month / Quarter / YTD (calendar year) go by the work-week
 * end date ([Paycheck.weekEndDate]; the pay date in [zone] only if that is unreadable); Week goes
 * by the paycheck's reporting week. Same rule as iOS.
 */
object PaycheckPeriodFilter {

    fun payDate(paycheck: Paycheck, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(paycheck.payDateMillis).atZone(zone).toLocalDate()

    fun periodDate(paycheck: Paycheck, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        runCatching { LocalDate.parse(paycheck.weekEndDate.trim()) }.getOrNull() ?: payDate(paycheck, zone)

    fun matches(paycheck: Paycheck, sel: PaycheckPeriodSelection, today: LocalDate, zone: ZoneId): Boolean {
        val date = periodDate(paycheck, zone)
        return when (sel.period) {
            PaycheckPeriod.ALL -> true
            PaycheckPeriod.WEEK -> paycheck.weekNumber == sel.week.weekNumber && paycheck.year == sel.week.year
            PaycheckPeriod.YTD -> date.year == today.year
            PaycheckPeriod.MONTH -> YearMonth.from(date) == sel.month
            PaycheckPeriod.QUARTER -> date.year == sel.month.year && quarterOf(date.monthValue) == sel.quarter
        }
    }

    private fun quarterOf(month: Int): Int = (month - 1) / PaycheckPeriodSelection.MONTHS_PER_QUARTER + 1

    /** Newest first: pay date, then week, then id. */
    fun inPeriod(
        entries: List<Paycheck>,
        selection: PaycheckPeriodSelection,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<Paycheck> = entries
        .filter { matches(it, selection, today, zone) }
        .sortedWith(
            compareByDescending<Paycheck> { it.year }
                .thenByDescending { it.weekNumber }
                .thenByDescending { it.payDateMillis }
                .thenByDescending { it.id },
        )
}
