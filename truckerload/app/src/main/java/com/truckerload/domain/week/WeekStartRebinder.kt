package com.truckerload.domain.week

import com.truckerload.domain.model.Diesel
import com.truckerload.domain.model.DieselJournalFilter
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.parser.PaycheckStatementFields
import com.truckerload.domain.store.DieselStore
import com.truckerload.domain.store.LoadStore
import com.truckerload.domain.store.PaycheckStore
import com.truckerload.utils.formatIsoDate
import com.truckerload.utils.getWeekNumberAndYearFromDate
import com.truckerload.utils.getWeekNumberAndYearFromTimestamp
import com.truckerload.utils.getWeekRange
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Rewrites persisted weekNumber/year (and diesel/paycheck week labels) after the
 * driver changes the loads or diesel week-start day. Does not bump [Diesel.addedAt]
 * or [Paycheck.addedAt].
 */
object WeekStartRebinder {
    private const val ISO_DATE_LENGTH = 10

    suspend fun rebind(loads: LoadStore, diesel: DieselStore, paychecks: PaycheckStore) {
        loads.refreshReportingWeeks()
        diesel.replaceReportingWeeks(recomputeDiesel(diesel.getAllDieselOnce()))
        paychecks.replaceReportingWeeks(recomputePaychecks(paychecks.getAllPaychecksOnce()))
    }

    fun recomputeDiesel(entries: List<Diesel>): List<Diesel> {
        val firstDay = WeekStartRuntime.diesel
        val anchors = DieselJournalFilter.reportingAnchors(entries)
        return entries.mapIndexedNotNull { index, diesel ->
            val anchor = anchors.getOrNull(index) ?: diesel
            val (weekNumber, year) = getWeekNumberAndYearFromTimestamp(anchor.addedAt, firstDay)
            val (start, end, label) = getWeekRange(weekNumber, year, firstDay)
            if (
                diesel.weekNumber == weekNumber &&
                diesel.year == year &&
                diesel.weekStartDate == start &&
                diesel.weekEndDate == end &&
                diesel.weekLabel == label
            ) {
                null
            } else {
                diesel.copy(
                    weekNumber = weekNumber,
                    year = year,
                    weekStartDate = start,
                    weekEndDate = end,
                    weekLabel = label,
                )
            }
        }
    }

    fun recomputePaychecks(entries: List<Paycheck>): List<Paycheck> {
        val firstDay = WeekStartRuntime.loads
        return entries.mapNotNull { paycheck ->
            val (weekNumber, year) = paycheckWeek(paycheck, firstDay)
            val (start, end, label) = getWeekRange(weekNumber, year, firstDay)
            if (
                paycheck.weekNumber == weekNumber &&
                paycheck.year == year &&
                paycheck.weekStartDate == start &&
                paycheck.weekEndDate == end &&
                paycheck.weekLabel == label
            ) {
                null
            } else {
                paycheck.copy(
                    weekNumber = weekNumber,
                    year = year,
                    weekStartDate = start,
                    weekEndDate = end,
                    weekLabel = label,
                )
            }
        }
    }

    fun dieselIsoInRange(addedAt: Long, startIso: String, endIso: String): Boolean {
        val iso = formatIsoDate(addedAt)
        return iso >= startIso && iso <= endIso
    }

    /**
     * Week bounds are rewritten on every rebind, so they cannot be the anchor.
     * The statement settlement date stays in [Paycheck.rawExtractedText]. Without
     * one, a day inside the stored period (not its first day) keeps the check on
     * the same week when the week-start day changes. [Paycheck.addedAt] is only
     * the last resort.
     */
    private fun paycheckWeek(paycheck: Paycheck, firstDay: WeekStartDay): Pair<Int, Int> {
        val anchor = paycheckAnchorIso(paycheck).takeIf { it.length >= ISO_DATE_LENGTH }
        return if (anchor != null) {
            getWeekNumberAndYearFromDate(anchor, firstDay)
        } else {
            getWeekNumberAndYearFromTimestamp(paycheck.addedAt, firstDay)
        }
    }

    private fun paycheckAnchorIso(paycheck: Paycheck): String = PaycheckStatementFields.settlementDate(
        paycheck.rawExtractedText,
    )?.takeIf { it.length >= ISO_DATE_LENGTH }
        ?: interiorPeriodDate(paycheck.weekStartDate, paycheck.weekEndDate)
        ?: formatIsoDate(paycheck.addedAt)

    private fun interiorPeriodDate(startRaw: String, endRaw: String): String? {
        val startDate = runCatching { LocalDate.parse(startRaw.take(ISO_DATE_LENGTH)) }.getOrNull()
        val endDate = runCatching { LocalDate.parse(endRaw.take(ISO_DATE_LENGTH)) }.getOrNull()
        if (startDate == null || endDate == null || !endDate.isAfter(startDate)) return null
        val days = ChronoUnit.DAYS.between(startDate, endDate)
        return startDate.plusDays(days / 2).toString()
    }
}
