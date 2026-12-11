@file:Suppress("MagicNumber") // IRS/SSA figures are the data itself.

package com.truckerload.domain.tax

/** Filing status; storage key is [key]. Unknown = [SINGLE]. */
enum class FilingStatus(val key: String) {
    SINGLE("single"),
    MARRIED_JOINT("married_joint"),
    HEAD_OF_HOUSEHOLD("head_of_household"),
    ;

    companion object {
        fun fromKey(raw: String?): FilingStatus = entries.firstOrNull { it.key == raw?.trim()?.lowercase() } ?: SINGLE
    }
}

/** One bracket: income up to [upToCents] (null = no limit) taxed at [rateBp] basis points (2200 = 22%). */
data class TaxBracket(val upToCents: Long?, val rateBp: Int)

/** Federal figures for one year and filing status. All money is integer cents. */
data class TaxTable(
    val year: Int,
    val filingStatus: FilingStatus,
    val standardDeductionCents: Long,
    val oasdiWageBaseCents: Long,
    val addlMedicareThresholdCents: Long,
    val brackets: List<TaxBracket>,
)

/**
 * Bundled IRS tables (same values on iOS). Sources:
 * - 2024: Rev. Proc. 2023-34; 2025: Rev. Proc. 2024-40 with the OBBBA (P.L. 119-21) standard deduction;
 *   2026: Rev. Proc. 2025-32.
 * - Social Security wage base (SSA): $168,600 / $176,100 / $184,500.
 * - Additional Medicare threshold (Form 8959): $200,000 single and HOH, $250,000 married joint.
 */
object TaxTables {
    private const val CENTS = 100L

    private fun d(dollars: Long): Long = dollars * CENTS

    private fun brackets(vararg limits: Long): List<TaxBracket> {
        val rates = listOf(1000, 1200, 2200, 2400, 3200, 3500)
        return limits.mapIndexed { i, limit -> TaxBracket(d(limit), rates[i]) } + TaxBracket(null, 3700)
    }

    private val ADDL_MEDICARE_SINGLE = d(200_000)
    private val ADDL_MEDICARE_JOINT = d(250_000)

    private val SINGLE = FilingStatus.SINGLE
    private val JOINT = FilingStatus.MARRIED_JOINT
    private val HOH = FilingStatus.HEAD_OF_HOUSEHOLD

    /** Dollars in: year, status, standard deduction, SS wage base, then the six bracket tops. */
    private fun t(year: Int, status: FilingStatus, std: Long, wageBase: Long, vararg limits: Long): TaxTable = TaxTable(
        year = year,
        filingStatus = status,
        standardDeductionCents = d(std),
        oasdiWageBaseCents = d(wageBase),
        addlMedicareThresholdCents = if (status == JOINT) ADDL_MEDICARE_JOINT else ADDL_MEDICARE_SINGLE,
        brackets = brackets(*limits),
    )

    val all: List<TaxTable> = listOf(
        t(2024, SINGLE, 14_600, 168_600, 11_600, 47_150, 100_525, 191_950, 243_725, 609_350),
        t(2024, JOINT, 29_200, 168_600, 23_200, 94_300, 201_050, 383_900, 487_450, 731_200),
        t(2024, HOH, 21_900, 168_600, 16_550, 63_100, 100_500, 191_950, 243_700, 609_350),
        t(2025, SINGLE, 15_750, 176_100, 11_925, 48_475, 103_350, 197_300, 250_525, 626_350),
        t(2025, JOINT, 31_500, 176_100, 23_850, 96_950, 206_700, 394_600, 501_050, 751_600),
        t(2025, HOH, 23_625, 176_100, 17_000, 64_850, 103_350, 197_300, 250_500, 626_350),
        t(2026, SINGLE, 16_100, 184_500, 12_400, 50_400, 105_700, 201_775, 256_225, 640_600),
        t(2026, JOINT, 32_200, 184_500, 24_800, 100_800, 211_400, 403_550, 512_450, 768_700),
        t(2026, HOH, 24_150, 184_500, 17_700, 67_450, 105_700, 201_750, 256_200, 640_600),
    )

    val firstYear: Int get() = all.minOf { it.year }
    val latestYear: Int get() = all.maxOf { it.year }

    /** Table for [year]: older years use the oldest table, newer years the latest one. */
    fun tableFor(year: Int, status: FilingStatus): TaxTable {
        val y = year.coerceIn(firstYear, latestYear)
        return all.first { it.year == y && it.filingStatus == status }
    }
}
