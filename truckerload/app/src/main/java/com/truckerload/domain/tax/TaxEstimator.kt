@file:Suppress("MagicNumber") // IRS/SSA figures and calendar dates are the data itself.

package com.truckerload.domain.tax

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Federal tax figures for one year, single filer. Sources (checked Nov 2026):
 * - Brackets: Rev. Proc. 2023-34 (2024), Rev. Proc. 2024-40 (2025), Rev. Proc. 2025-32 (2026).
 * - Standard deduction: $14,600 (2024); $15,750 (2025, raised by P.L. 119-21 / OBBBA); $16,100 (2026).
 * - Social Security wage base: SSA — $168,600 (2024), $176,100 (2025), $184,500 (2026).
 */
data class TaxYearTable(
    val year: Int,
    val standardDeduction: Double,
    val socialSecurityWageBase: Double,
    /** Upper limit of each bracket (last = no limit) to its rate. */
    val brackets: List<Pair<Double, Double>>,
)

/** Result of [TaxEstimator.estimate]. All amounts are yearly US dollars. */
data class TaxEstimate(
    /** Gross income minus diesel, maintenance, other expenses and per diem (Schedule C style). */
    val netProfit: Double,
    val selfEmploymentTax: Double,
    /** Half of SE tax, deducted before income tax (Schedule 1). */
    val halfSeDeduction: Double,
    val standardDeduction: Double,
    /** Income the brackets apply to. */
    val taxableIncome: Double,
    val federalIncomeTax: Double,
    val totalEstimatedTax: Double,
    /** Year whose IRS table was used (latest known when [requestedYear] is newer). */
    val tableYear: Int,
    val requestedYear: Int,
)

/**
 * Honest *estimate* of a self-employed driver's federal tax (single filer):
 * net profit → SE tax on 92.35% (12.4% up to the wage base + 2.9% + 0.9% over $200k) →
 * minus half of SE tax and the standard deduction → current-year brackets.
 * Not included: QBI deduction, credits, state tax, other income — the screen says "estimate".
 */
object TaxEstimator {
    private const val SE_EARNINGS_SHARE = 0.9235
    private const val SOCIAL_SECURITY_RATE = 0.124
    private const val MEDICARE_RATE = 0.029
    private const val ADDITIONAL_MEDICARE_RATE = 0.009
    private const val ADDITIONAL_MEDICARE_THRESHOLD_SINGLE = 200_000.0
    private const val SE_TAX_MIN_EARNINGS = 400.0

    val tables: List<TaxYearTable> = listOf(
        TaxYearTable(
            year = 2024,
            standardDeduction = 14_600.0,
            socialSecurityWageBase = 168_600.0,
            brackets = listOf(
                11_600.0 to 0.10,
                47_150.0 to 0.12,
                100_525.0 to 0.22,
                191_950.0 to 0.24,
                243_725.0 to 0.32,
                609_350.0 to 0.35,
                Double.MAX_VALUE to 0.37,
            ),
        ),
        TaxYearTable(
            year = 2025,
            standardDeduction = 15_750.0,
            socialSecurityWageBase = 176_100.0,
            brackets = listOf(
                11_925.0 to 0.10,
                48_475.0 to 0.12,
                103_350.0 to 0.22,
                197_300.0 to 0.24,
                250_525.0 to 0.32,
                626_350.0 to 0.35,
                Double.MAX_VALUE to 0.37,
            ),
        ),
        TaxYearTable(
            year = 2026,
            standardDeduction = 16_100.0,
            socialSecurityWageBase = 184_500.0,
            brackets = listOf(
                12_400.0 to 0.10,
                50_400.0 to 0.12,
                105_700.0 to 0.22,
                201_775.0 to 0.24,
                256_225.0 to 0.32,
                640_600.0 to 0.35,
                Double.MAX_VALUE to 0.37,
            ),
        ),
    )

    /** Table for [year]; older years use the oldest table, newer years the latest one. */
    fun tableFor(year: Int): TaxYearTable = tables.lastOrNull { it.year <= year } ?: tables.first()

    fun estimate(year: Int, grossIncome: Double, businessExpenses: Double, perDiemDeduction: Double): TaxEstimate {
        val table = tableFor(year)
        val netProfit = (grossIncome - businessExpenses - perDiemDeduction).coerceAtLeast(0.0)
        val seEarnings = netProfit * SE_EARNINGS_SHARE
        val seTax = if (seEarnings < SE_TAX_MIN_EARNINGS) {
            0.0
        } else {
            minOf(seEarnings, table.socialSecurityWageBase) * SOCIAL_SECURITY_RATE + seEarnings * MEDICARE_RATE
        }
        // Additional Medicare tax (Form 8959) is not part of the half-SE deduction.
        val additionalMedicare =
            (seEarnings - ADDITIONAL_MEDICARE_THRESHOLD_SINGLE).coerceAtLeast(0.0) * ADDITIONAL_MEDICARE_RATE
        val halfSe = seTax / 2
        val taxable = (netProfit - halfSe - table.standardDeduction).coerceAtLeast(0.0)
        val incomeTax = bracketTax(taxable, table.brackets)
        return TaxEstimate(
            netProfit = netProfit,
            selfEmploymentTax = seTax + additionalMedicare,
            halfSeDeduction = halfSe,
            standardDeduction = table.standardDeduction,
            taxableIncome = taxable,
            federalIncomeTax = incomeTax,
            totalEstimatedTax = seTax + additionalMedicare + incomeTax,
            tableYear = table.year,
            requestedYear = year,
        )
    }

    internal fun bracketTax(taxable: Double, brackets: List<Pair<Double, Double>>): Double {
        var tax = 0.0
        var lower = 0.0
        for ((upper, rate) in brackets) {
            if (taxable <= lower) break
            tax += (minOf(taxable, upper) - lower) * rate
            lower = upper
        }
        return tax
    }
}

/** Next estimated-tax due date (Form 1040-ES), counted in calendar days; due day itself = 0. */
data class QuarterlyDeadline(val quarter: Int, val date: LocalDate, val daysUntil: Int)

object QuarterlyTaxDates {
    /**
     * Apr 15 (Q1), Jun 15 (Q2), Sep 15 (Q3) and Jan 15 of the next year (Q4). A due date on a
     * weekend or a federal holiday (MLK Day, DC Emancipation Day) moves to the next business day.
     * Pure LocalDate math: no time-of-day or DST effects, and Jan 1–15 still shows Q4.
     */
    fun next(today: LocalDate): QuarterlyDeadline {
        val candidates = listOf(today.year - 1, today.year).flatMap { taxYear ->
            listOf(
                1 to LocalDate.of(taxYear, 4, 15),
                2 to LocalDate.of(taxYear, 6, 15),
                3 to LocalDate.of(taxYear, 9, 15),
                4 to LocalDate.of(taxYear + 1, 1, 15),
            )
        }.map { (quarter, nominal) -> quarter to businessDayOnOrAfter(nominal) }
        val (quarter, due) = candidates.sortedBy { it.second }.first { !it.second.isBefore(today) }
        return QuarterlyDeadline(quarter, due, ChronoUnit.DAYS.between(today, due).toInt())
    }

    internal fun businessDayOnOrAfter(date: LocalDate): LocalDate {
        var d = date
        while (d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY || isFederalHoliday(d)) {
            d = d.plusDays(1)
        }
        return d
    }

    private fun isFederalHoliday(d: LocalDate): Boolean {
        val mlk = LocalDate.of(d.year, 1, 1).with(TemporalAdjusters.dayOfWeekInMonth(3, DayOfWeek.MONDAY))
        val emancipation = LocalDate.of(d.year, 4, 16).let {
            when (it.dayOfWeek) {
                DayOfWeek.SATURDAY -> it.minusDays(1)
                DayOfWeek.SUNDAY -> it.plusDays(1)
                else -> it
            }
        }
        return d == mlk || d == emancipation
    }
}
