package com.truckerload.domain.finance

import java.time.DayOfWeek

/** Additive totals of one window. Every record goes by its OWN business date. */
data class PeriodTotals(
    val loadCount: Int = 0,
    val grossCents: Long = 0L,
    val penaltiesCents: Long = 0L,
    val miles: Double = 0.0,
    val fuelCents: Long = 0L,
    val otherExpensesCents: Long = 0L,
    val pendingExcludedCents: Long = 0L,
    val reimbursedExcludedCents: Long = 0L,
    val maintenanceCents: Long = 0L,
    val estOperatingNetCents: Long = 0L,
    val paychecksNetCents: Long = 0L,
    val paycheckCount: Int = 0,
    /** True when the window holds any fuel, expense or maintenance record. */
    val hasCostRecords: Boolean = false,
) {
    val operatingCostsCents: Long get() = penaltiesCents + fuelCents + otherExpensesCents + maintenanceCents
}

/** KPI tiles; null means "not available" (UI shows an em dash, never 0). */
data class PeriodKpis(
    val mpgTenths: Long?,
    val fuelPerMileCents: Long?,
    val grossPerMileCents: Long?,
    val costPerMileCents: Long?,
    val netPerMileCents: Long?,
    val avgPerLoadCents: Long?,
    val bestWeekGrossCents: Long?,
    val operatingCostsCents: Long,
)

/** Goal earned-side basis for each mode, plus the breakeven threshold per mode. */
data class GoalBasis(
    val gross: Long,
    val afterDiesel: Long,
    val afterAllCosts: Long,
    val breakevenGross: Long,
    val breakevenAfterDiesel: Long,
    val breakevenAfterAllCosts: Long,
)

data class TaxDeductionTotals(val dieselCents: Long, val miscCents: Long, val maintenanceCents: Long)

data class ExpenseSummary(
    val myCostCents: Long,
    val pendingCents: Long,
    val reimbursedCents: Long,
    val totalLoggedCents: Long,
    val entryCount: Int,
    val byCategoryAllStatusesCents: Map<ExpenseCategory, Long>,
)

/** One pure engine for Est. Operating Net, KPIs, goal, tax and expense totals. */
object FinanceMetrics {
    private const val MPG_COVERAGE_NUM = 9L
    private const val MPG_COVERAGE_DEN = 10L
    private const val MILLI = 1000.0
    private const val TENTHS = 10L
    private const val PERMILLE = 1000L

    fun totals(records: FinanceRecords, window: DateWindow): PeriodTotals {
        val loads = records.loads.filter { it.businessDate in window }
        val fuel = records.fuel.filter { it.fillDate in window }
        val exps = records.expenses.filter { it.date in window }
        val maint = records.maintenance.filter { it.serviceDate in window }
        val pays = records.paychecks.filter { it.weekEndDate in window }
        val gross = loads.sumOf { it.rateCents }
        val pen = loads.sumOf { it.penaltiesCents }
        val fuelc = fuel.sumOf { it.totalCents }
        val oop = exps.filter { it.reimbStatus == ReimbStatus.NONE }.sumOf { it.amountCents }
        val mc = maint.sumOf { it.amountCents }
        return PeriodTotals(
            loadCount = loads.size,
            grossCents = gross,
            penaltiesCents = pen,
            miles = loads.sumOf { it.miles },
            fuelCents = fuelc,
            otherExpensesCents = oop,
            pendingExcludedCents = exps.filter { it.reimbStatus == ReimbStatus.PENDING }.sumOf { it.amountCents },
            reimbursedExcludedCents = exps.filter { it.reimbStatus == ReimbStatus.REIMBURSED }.sumOf { it.amountCents },
            maintenanceCents = mc,
            estOperatingNetCents = estOperatingNetCents(gross, pen, fuelc, oop, mc),
            paychecksNetCents = pays.sumOf { it.netCents },
            paycheckCount = pays.size,
            hasCostRecords = fuel.isNotEmpty() || exps.isNotEmpty() || maint.isNotEmpty(),
        )
    }

    /** Est. Operating Net = gross - penalties - fuel - out-of-pocket expenses - maintenance. */
    fun estOperatingNetCents(gross: Long, penalties: Long, fuel: Long, outOfPocket: Long, maintenance: Long): Long =
        gross - penalties - fuel - outOfPocket - maintenance

    fun kpis(records: FinanceRecords, window: DateWindow, weekStartDay: DayOfWeek): PeriodKpis =
        kpis(records, window, FinancePeriods.weekBuckets(window, weekStartDay))

    fun kpis(records: FinanceRecords, window: DateWindow, buckets: List<WeekBucket>): PeriodKpis {
        val t = totals(records, window)
        val fuel = records.fuel.filter { it.fillDate in window }
        val galFills = fuel.filter { (it.gallons ?: 0.0) > 0.0 }
        val gallons = galFills.sumOf { it.gallons ?: 0.0 }
        val covered = galFills.sumOf { it.totalCents }
        // MPG only when fills with gallons cover >= 90% of fuel dollars.
        val coverageOk = t.fuelCents > 0L && covered * MPG_COVERAGE_DEN >= t.fuelCents * MPG_COVERAGE_NUM
        val mpg = if (t.miles > 0.0 && gallons > 0.0 && coverageOk) {
            FinanceMath.divHalfAway(Math.round(t.miles * MILLI) * TENTHS, Math.round(gallons * MILLI))
        } else {
            null
        }
        val loads = records.loads.filter { it.businessDate in window }
        val best = if (loads.isEmpty()) {
            null
        } else {
            buckets.maxOfOrNull { b -> loads.filter { b.contains(it.businessDate) }.sumOf { it.rateCents } }
        }
        val cost = t.operatingCostsCents
        return PeriodKpis(
            mpgTenths = mpg,
            fuelPerMileCents = FinanceMath.perMileCents(t.fuelCents, t.miles),
            grossPerMileCents = FinanceMath.perMileCents(t.grossCents, t.miles),
            costPerMileCents = FinanceMath.perMileCents(cost, t.miles),
            netPerMileCents = FinanceMath.perMileCents(t.estOperatingNetCents, t.miles),
            avgPerLoadCents = t.loadCount.takeIf { it > 0 }
                ?.let { FinanceMath.divHalfAway(t.grossCents, it.toLong()) },
            bestWeekGrossCents = best,
            operatingCostsCents = cost,
        )
    }

    /** Tenths of a percent vs prior; null when prior net is 0 or there is no prior (All). */
    fun deltaTenthsPercent(net: Long, priorNet: Long?): Long? {
        if (priorNet == null || priorNet == 0L) return null
        return FinanceMath.divHalfAway((net - priorNet) * PERMILLE, kotlin.math.abs(priorNet))
    }

    /** Gross per bucket; X labels and values come from the same [buckets] list. */
    fun grossByBucket(records: FinanceRecords, buckets: List<WeekBucket>): List<Long> =
        buckets.map { b -> records.loads.filter { b.contains(it.businessDate) }.sumOf { it.rateCents } }

    fun netByBucket(records: FinanceRecords, buckets: List<WeekBucket>): List<Long> =
        buckets.map { b -> totals(records, DateWindow(b.from, b.to)).estOperatingNetCents }

    @Suppress("LongParameterList") // Mirrors the shared `goalEarned` vector inputs.
    fun goalBasis(
        grossCents: Long,
        dieselCents: Long,
        otherExpensesCents: Long,
        maintenanceCents: Long,
        penaltiesCents: Long,
        fixedCostsCents: Long,
    ): GoalBasis = GoalBasis(
        gross = grossCents,
        afterDiesel = grossCents - dieselCents,
        afterAllCosts = estOperatingNetCents(
            grossCents,
            penaltiesCents,
            dieselCents,
            otherExpensesCents,
            maintenanceCents,
        ),
        breakevenGross = fixedCostsCents + dieselCents,
        breakevenAfterDiesel = fixedCostsCents,
        breakevenAfterAllCosts = fixedCostsCents,
    )

    /** Deductions by the record's own date year; misc counts only status none. */
    fun taxDeductions(records: FinanceRecords, year: Int): TaxDeductionTotals {
        val p = "%04d-".format(year)
        return TaxDeductionTotals(
            dieselCents = records.fuel.filter { it.fillDate.startsWith(p) }.sumOf { it.totalCents },
            miscCents = records.expenses
                .filter { it.date.startsWith(p) && it.reimbStatus == ReimbStatus.NONE }
                .sumOf { it.amountCents },
            maintenanceCents = records.maintenance.filter { it.serviceDate.startsWith(p) }.sumOf { it.amountCents },
        )
    }

    fun expenseSummary(expenses: List<FinExpense>): ExpenseSummary {
        val my = expenses.filter { it.reimbStatus == ReimbStatus.NONE }.sumOf { it.amountCents }
        val pend = expenses.filter { it.reimbStatus == ReimbStatus.PENDING }.sumOf { it.amountCents }
        val reimb = expenses.filter { it.reimbStatus == ReimbStatus.REIMBURSED }.sumOf { it.amountCents }
        return ExpenseSummary(
            myCostCents = my,
            pendingCents = pend,
            reimbursedCents = reimb,
            totalLoggedCents = my + pend + reimb,
            entryCount = expenses.size,
            byCategoryAllStatusesCents = expenses.groupBy { it.category }
                .mapValues { (_, rows) -> rows.sumOf { it.amountCents } },
        )
    }

    /** Edit a fill: [addedAtMs] is never bumped; [newFillDate] null keeps the stored date. */
    fun editFuel(fill: FinFuel, totalCents: Long, newFillDate: String?): FinFuel =
        fill.copy(totalCents = totalCents, fillDate = newFillDate ?: fill.fillDate)
}
