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
    override fun compareTo(other: PaycheckWeekKey): Int =
        compareValuesBy(this, other, PaycheckWeekKey::year, PaycheckWeekKey::weekNumber)
}

/**
 * The selected tab plus where its ‹ › stepper points. [month] drives Month and Quarter;
 * [week] drives Week. YTD and All have no stepper.
 */
data class PaycheckPeriodSelection(
    val period: PaycheckPeriod,
    val month: YearMonth,
    val week: PaycheckWeekKey,
) {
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

    fun firstMonthOfQuarter(): YearMonth = YearMonth.of(month.year, (quarter - 1) * MONTHS_PER_QUARTER + 1)

    private companion object {
        const val MONTHS_PER_QUARTER = 3
    }
}

/**
 * Which paychecks belong to a period. Month / Quarter / YTD go by the pay date
 * ([Paycheck.payDateMillis], in [zone]); Week goes by the paycheck's reporting week.
 */
object PaycheckPeriodFilter {

    fun payDate(paycheck: Paycheck, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(paycheck.payDateMillis).atZone(zone).toLocalDate()

    fun matches(
        paycheck: Paycheck,
        selection: PaycheckPeriodSelection,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean = when (selection.period) {
        PaycheckPeriod.ALL -> true
        PaycheckPeriod.WEEK ->
            paycheck.weekNumber == selection.week.weekNumber && paycheck.year == selection.week.year
        PaycheckPeriod.YTD -> payDate(paycheck, zone).year == today.year
        PaycheckPeriod.MONTH -> YearMonth.from(payDate(paycheck, zone)) == selection.month
        PaycheckPeriod.QUARTER -> {
            val date = payDate(paycheck, zone)
            date.year == selection.month.year && (date.monthValue - 1) / 3 + 1 == selection.quarter
        }
    }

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
