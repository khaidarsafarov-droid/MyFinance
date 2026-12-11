package com.truckerload.domain.tax

import com.truckerload.domain.finance.DateWindow
import com.truckerload.domain.finance.FinPaycheck
import com.truckerload.domain.finance.FinanceMetrics
import com.truckerload.domain.finance.FinanceRecords
import java.time.LocalDate

/** Where the year's tax income came from. */
data class TaxIncome(
    val incomeCents: Long,
    val driverType: DriverType,
    val paycheckCount: Int = 0,
    val paychecksGrossCents: Long = 0L,
    val paychecksNetCents: Long = 0L,
    /** Paychecks in the year with no gross (or gross 0). */
    val missingGrossCount: Int = 0,
    val missingGrossNetCents: Long = 0L,
    /** True when [missingGrossNetCents] was added to income (the driver allowed the net fallback). */
    val netFallbackUsed: Boolean = false,
    val loadGrossCents: Long = 0L,
    val loadPenaltiesCents: Long = 0L,
)

/** Deductions of a tax year, from [FinanceMetrics] (fuel fillDate, maintenance serviceDate, expenses status none). */
data class TaxDeductions(val fuelCents: Long, val maintenanceCents: Long, val otherExpensesCents: Long) {
    val totalCents: Long get() = fuelCents + maintenanceCents + otherExpensesCents
}

object TaxIncomeRules {

    /** Paycheck tax date. Stage 1: the work-week END date (same as Salary). */
    fun paycheckTaxDate(p: FinPaycheck): String = p.weekEndDate

    fun yearWindow(year: Int): DateWindow {
        val first = LocalDate.of(year, 1, 1)
        return DateWindow(first, first.plusYears(1).minusDays(1))
    }

    fun deductions(records: FinanceRecords, year: Int): TaxDeductions {
        val d = FinanceMetrics.taxDeductions(records, year)
        return TaxDeductions(d.dieselCents, d.maintenanceCents, d.miscCents)
    }

    /**
     * Leased / W-2: paychecks dated in [year]; a paycheck without gross is never silently replaced
     * by its net unless [allowNetFallback]. Own authority: load gross − penalties by delivery date.
     */
    fun income(records: FinanceRecords, year: Int, driverType: DriverType, allowNetFallback: Boolean): TaxIncome {
        val prefix = "%04d-".format(year)
        val checks = records.paychecks.filter { paycheckTaxDate(it).startsWith(prefix) }
        val withGross = checks.filter { (it.grossCents ?: 0L) > 0L }
        val missing = checks - withGross.toSet()
        val grossSum = withGross.sumOf { it.grossCents ?: 0L }
        val missingNet = missing.sumOf { it.netCents }
        val base = TaxIncome(
            incomeCents = 0L,
            driverType = driverType,
            paycheckCount = checks.size,
            paychecksGrossCents = grossSum,
            paychecksNetCents = checks.sumOf { it.netCents },
            missingGrossCount = missing.size,
            missingGrossNetCents = missingNet,
        )
        return when (driverType) {
            DriverType.OWNER_OPERATOR_AUTHORITY -> {
                val t = FinanceMetrics.totals(records, yearWindow(year))
                base.copy(
                    incomeCents = t.grossCents - t.penaltiesCents,
                    loadGrossCents = t.grossCents,
                    loadPenaltiesCents = t.penaltiesCents,
                    missingGrossCount = 0,
                    missingGrossNetCents = 0L,
                )
            }

            DriverType.OWNER_OPERATOR_LEASED, DriverType.COMPANY_W2 -> {
                val fallback = allowNetFallback && missing.isNotEmpty()
                base.copy(incomeCents = grossSum + if (fallback) missingNet else 0L, netFallbackUsed = fallback)
            }
        }
    }
}
