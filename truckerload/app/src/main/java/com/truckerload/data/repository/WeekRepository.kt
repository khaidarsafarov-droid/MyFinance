package com.truckerload.data.repository

import com.truckerload.domain.finance.DateWindow
import com.truckerload.domain.finance.FinanceDates
import com.truckerload.domain.finance.FinanceMetrics
import com.truckerload.domain.finance.FinanceRecords
import com.truckerload.domain.model.Diesel
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.model.WeekSummary
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.sum
import com.truckerload.domain.store.WeekSummaryStore
import com.truckerload.domain.week.WeekStartRebinder
import com.truckerload.utils.getWeekRange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn

class WeekRepository(
    private val loadRepository: LoadRepository,
    private val paycheckRepository: PaycheckRepository,
    private val dieselRepository: DieselRepository,
    /** Null in tests that only need gross / paycheck / diesel; net then uses loads and fuel only. */
    private val finance: FinanceRecordsRepository? = null,
) : WeekSummaryStore {

    fun getWeekSummary(weekNumber: Int, year: Int): Flow<WeekSummary> {
        val loads = loadRepository.getLoadsByWeek(weekNumber, year)
        val paychecks = paycheckRepository.getPaychecksForWeek(weekNumber, year)
        val diesel = dieselRepository.getAllDiesel()
        return combine(loads, paychecks, diesel) { loadList, paycheckList, allDiesel ->
            summarize(weekNumber, year, loadList, paycheckList, allDiesel, finance?.once())
        }.flowOn(Dispatchers.IO)
    }

    override suspend fun getWeekSummaryOnce(weekNumber: Int, year: Int): WeekSummary = summarize(
        weekNumber,
        year,
        loadRepository.getLoadsByWeek(weekNumber, year).first(),
        paycheckRepository.getPaychecksForWeek(weekNumber, year).first(),
        dieselRepository.getAllDieselOnce(),
        finance?.once(),
    )

    @Suppress("LongParameterList")
    private fun summarize(
        weekNumber: Int,
        year: Int,
        loadList: List<Load>,
        paycheckList: List<Paycheck>,
        allDiesel: List<Diesel>,
        records: FinanceRecords?,
    ): WeekSummary {
        val (weekStartDate, weekEndDate, weekLabel) = getWeekRange(weekNumber, year)
        val dieselList = allDiesel.filter { WeekStartRebinder.dieselIsoInRange(it, weekStartDate, weekEndDate) }
        val dieselCents = dieselList.map { it.totalAmount }.sum().cents
        val window = FinanceDates.parseIso(weekStartDate)?.let { s ->
            DateWindow(s, FinanceDates.parseIso(weekEndDate) ?: s.plusDays(WEEK_LAST_DAY))
        }
        val totals = if (records != null && window != null) FinanceMetrics.totals(records, window) else null
        val grossCents = loadList.map { it.totalRate }.sum().cents
        val penalties = loadList.sumOf { load -> load.penalties.sumOf { it.amount.cents } }
        val paycheckAmount = paycheckList.firstOrNull()?.netAmount?.cents?.div(CENTS) ?: 0.0
        return WeekSummary(
            weekNumber = weekNumber,
            year = year,
            weekLabel = weekLabel,
            weekStartDate = weekStartDate,
            weekEndDate = weekEndDate,
            loadsCount = loadList.size,
            totalLoadRate = grossCents / CENTS,
            totalMiles = loadList.sumOf { it.drivenMiles },
            // Paycheck amount comes only from Paycheck.netAmount; it is never subtracted from net.
            paycheckAmount = paycheckAmount,
            hasPaycheck = paycheckList.isNotEmpty(),
            dieselAmount = dieselCents / CENTS,
            hasDiesel = dieselList.isNotEmpty(),
            estOperatingNetCents = totals?.estOperatingNetCents
                ?: FinanceMetrics.estOperatingNetCents(grossCents, penalties, dieselCents, 0L, 0L),
            hasCostRecords = totals?.hasCostRecords ?: dieselList.isNotEmpty(),
        )
    }

    /** Loads of the trucking week (for callers that show the week's list). */
    suspend fun getWeekLoadsOnce(weekNumber: Int, year: Int): List<Load> {
        val loads = loadRepository.getLoadsByWeek(weekNumber, year)
        return loads.first()
    }

    private companion object {
        const val CENTS = 100.0
        const val WEEK_LAST_DAY = 6L
    }
}
