package com.truckerload.domain.tax

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Audit G3-17 (critical #7): honest estimate with per-year IRS tables and correct Q4 date. */
class TaxEstimatorTest {

    private fun table(year: Int) = TaxEstimator.tableFor(year).brackets

    @Test
    fun brackets_matchIrsCumulativeAmounts() {
        // Rev. Proc. 2025-32, Table 3 (single), 2026.
        assertEquals(5_800.0, TaxEstimator.bracketTax(50_400.0, table(2026)), 0.01)
        assertEquals(17_966.0, TaxEstimator.bracketTax(105_700.0, table(2026)), 0.01)
        assertEquals(41_024.0, TaxEstimator.bracketTax(201_775.0, table(2026)), 0.01)
        assertEquals(58_448.0, TaxEstimator.bracketTax(256_225.0, table(2026)), 0.01)
        assertEquals(192_979.25, TaxEstimator.bracketTax(640_600.0, table(2026)), 0.01)
        // Rev. Proc. 2024-40, Table 3 (single), 2025.
        assertEquals(5_578.50, TaxEstimator.bracketTax(48_475.0, table(2025)), 0.01)
        assertEquals(188_769.75, TaxEstimator.bracketTax(626_350.0, table(2025)), 0.01)
        // Rev. Proc. 2023-34 (single), 2024.
        assertEquals(5_426.0, TaxEstimator.bracketTax(47_150.0, table(2024)), 0.01)
    }

    @Test
    fun standardDeductionAndWageBase_perYear() {
        assertEquals(14_600.0, TaxEstimator.tableFor(2024).standardDeduction, 0.0)
        assertEquals(15_750.0, TaxEstimator.tableFor(2025).standardDeduction, 0.0)
        assertEquals(16_100.0, TaxEstimator.tableFor(2026).standardDeduction, 0.0)
        assertEquals(184_500.0, TaxEstimator.tableFor(2026).socialSecurityWageBase, 0.0)
        assertEquals(2026, TaxEstimator.tableFor(2027).year)
        assertEquals(2024, TaxEstimator.tableFor(2023).year)
    }

    @Test
    fun typicalDriver2026_fullChain() {
        val e = TaxEstimator.estimate(2026, grossIncome = 100_000.0, businessExpenses = 20_000.0, perDiemDeduction = 10_000.0)
        assertEquals(70_000.0, e.netProfit, 0.01)
        assertEquals(9_890.69, e.selfEmploymentTax, 0.01) // 70,000 × 92.35% × 15.3%
        assertEquals(4_945.34, e.halfSeDeduction, 0.01)
        assertEquals(48_954.66, e.taxableIncome, 0.01) // 70,000 − 4,945.34 − 16,100
        assertEquals(5_626.56, e.federalIncomeTax, 0.01)
        assertEquals(15_517.24, e.totalEstimatedTax, 0.01)
    }

    @Test
    fun highIncome_capsSocialSecurity_addsAdditionalMedicare() {
        val e = TaxEstimator.estimate(2026, grossIncome = 300_000.0, businessExpenses = 0.0, perDiemDeduction = 0.0)
        val ss = 184_500.0 * 0.124
        val medicare = 277_050.0 * 0.029
        val additional = (277_050.0 - 200_000.0) * 0.009
        assertEquals(ss + medicare + additional, e.selfEmploymentTax, 0.01)
        assertEquals((ss + medicare) / 2, e.halfSeDeduction, 0.01)
    }

    @Test
    fun smallOrNegativeProfit_noTax() {
        assertEquals(0.0, TaxEstimator.estimate(2026, 400.0, 0.0, 0.0).selfEmploymentTax, 0.0)
        val loss = TaxEstimator.estimate(2026, 10_000.0, 15_000.0, 2_000.0)
        assertEquals(0.0, loss.netProfit, 0.0)
        assertEquals(0.0, loss.totalEstimatedTax, 0.0)
    }

    @Test
    fun quarterly_jan1to15_isStillQ4_andDueDayIsZero() {
        assertEquals(QuarterlyDeadline(4, LocalDate.of(2027, 1, 15), 48), QuarterlyTaxDates.next(LocalDate.of(2026, 11, 28)))
        assertEquals(QuarterlyDeadline(4, LocalDate.of(2027, 1, 15), 5), QuarterlyTaxDates.next(LocalDate.of(2027, 1, 10)))
        assertEquals(QuarterlyDeadline(4, LocalDate.of(2027, 1, 15), 0), QuarterlyTaxDates.next(LocalDate.of(2027, 1, 15)))
        assertEquals(1, QuarterlyTaxDates.next(LocalDate.of(2027, 1, 16)).quarter)
        assertEquals(LocalDate.of(2027, 4, 15), QuarterlyTaxDates.next(LocalDate.of(2027, 1, 16)).date)
    }

    @Test
    fun quarterly_weekendAndHolidayShift() {
        // Jan 15 2028 is Saturday, Monday Jan 17 is MLK Day → Tuesday Jan 18.
        assertEquals(LocalDate.of(2028, 1, 18), QuarterlyTaxDates.businessDayOnOrAfter(LocalDate.of(2028, 1, 15)))
        // Apr 15 2028 is Saturday; Emancipation Day (Sun Apr 16) observed Monday → Tuesday Apr 18.
        assertEquals(LocalDate.of(2028, 4, 18), QuarterlyTaxDates.businessDayOnOrAfter(LocalDate.of(2028, 4, 15)))
        assertEquals(LocalDate.of(2026, 9, 15), QuarterlyTaxDates.businessDayOnOrAfter(LocalDate.of(2026, 9, 15)))
    }
}
