package com.truckerload.domain.paycheck

import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.money.Money
import kotlin.math.abs

/** Loads logged in one reporting week. */
data class WeekLoads(val count: Int, val gross: Money)

/** A paycheck compared with the loads of its week. */
data class PaycheckLoadCheck(
    val loadCount: Int,
    val loadsGross: Money,
    /** Paycheck gross − loads gross; null when the paycheck has no gross. */
    val difference: Money?,
) {
    val status: Status get() = when {
        difference == null -> Status.NO_GROSS
        abs(difference.cents) < MATCH_TOLERANCE_CENTS -> Status.MATCHES
        difference.cents > 0 -> Status.ABOVE
        else -> Status.BELOW
    }

    enum class Status { MATCHES, ABOVE, BELOW, NO_GROSS }

    companion object {
        /** Under one dollar apart counts as a match (rounding on statements). */
        const val MATCH_TOLERANCE_CENTS = 100L

        /** Null when the week has no loads: there is nothing to compare. */
        fun of(paycheck: Paycheck, loads: Map<PaycheckWeekKey, WeekLoads>): PaycheckLoadCheck? {
            val week = loads[PaycheckWeekKey(paycheck.weekNumber, paycheck.year)] ?: return null
            if (week.count <= 0) return null
            return PaycheckLoadCheck(
                loadCount = week.count,
                loadsGross = week.gross,
                difference = paycheck.grossAmount?.let { it - week.gross },
            )
        }
    }
}

/**
 * Completed reporting weeks with no paycheck: from the week of the earliest paycheck up to the
 * week before [current], newest first, at most [maxWeeksBack] weeks back, skipping weeks
 * marked off duty (keyed by week start `yyyy-MM-dd`).
 */
object PaycheckMissingWeeks {

    const val MAX_WEEKS_BACK = 52

    fun find(
        paychecks: List<Paycheck>,
        offDutyWeekStarts: Set<String>,
        current: PaycheckWeekKey,
        previous: (PaycheckWeekKey) -> PaycheckWeekKey,
        weekStart: (PaycheckWeekKey) -> String,
        maxWeeksBack: Int = MAX_WEEKS_BACK,
    ): List<PaycheckWeekKey> {
        if (paychecks.isEmpty()) return emptyList()
        val paid = paychecks.map { PaycheckWeekKey(it.weekNumber, it.year) }.toSet()
        val earliest = paid.min()
        val missing = ArrayList<PaycheckWeekKey>()
        var week = previous(current)
        var steps = 0
        while (week >= earliest && steps < maxWeeksBack) {
            if (week !in paid && weekStart(week) !in offDutyWeekStarts) missing += week
            week = previous(week)
            steps += 1
        }
        return missing
    }
}

/** Same-week paychecks that make a new one a possible duplicate. */
object PaycheckDuplicates {
    fun sameWeek(existing: List<Paycheck>, week: PaycheckWeekKey, ignoreId: Int? = null): List<Paycheck> =
        existing.filter { it.weekNumber == week.weekNumber && it.year == week.year && it.id != ignoreId }
}
