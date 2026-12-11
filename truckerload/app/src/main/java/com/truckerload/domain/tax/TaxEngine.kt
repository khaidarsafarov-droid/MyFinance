package com.truckerload.domain.tax

import java.time.LocalDate

/** How the driver is paid; storage key is [key]. */
enum class DriverType(val key: String) {
    /** 1099 leased-on / settlement driver: income = paycheck gross. */
    OWNER_OPERATOR_LEASED("owner_operator_leased"),

    /** Own authority / broker-direct: income = load gross − penalties by delivery date. */
    OWNER_OPERATOR_AUTHORITY("owner_operator_authority"),

    /** Company W-2 driver: summary only, no Schedule C / SE tax estimate. */
    COMPANY_W2("company_w2"),
    ;

    companion object {
        fun fromKey(raw: String?): DriverType? = entries.firstOrNull { it.key == raw?.trim()?.lowercase() }

        /** Default when the driver never picked one: loads but no paychecks = own authority. */
        fun inferred(hasLoads: Boolean, hasPaychecks: Boolean): DriverType =
            if (hasLoads && !hasPaychecks) OWNER_OPERATOR_AUTHORITY else OWNER_OPERATOR_LEASED
    }
}

/** Yearly inputs, integer cents. [perDiemCents] is the deductible (80%) amount. */
data class TaxInput(
    val year: Int,
    val filingStatus: FilingStatus = FilingStatus.SINGLE,
    val driverType: DriverType = DriverType.OWNER_OPERATOR_LEASED,
    val incomeCents: Long,
    val fuelCents: Long = 0L,
    val maintenanceCents: Long = 0L,
    val otherExpensesCents: Long = 0L,
    val perDiemCents: Long = 0L,
)

/**
 * Every IRS line item rounded half-up to the cent;
 * [totalEstimatedTaxCents] = [seTaxCents] + [federalIncomeTaxCents].
 */
data class TaxResult(
    val tableYear: Int,
    /** True when the year is newer than the latest bundled table (banner "Using 2026 IRS rates …"). */
    val usesLatestTable: Boolean,
    /** Company W-2: only the paycheck summary is shown; every tax line below is 0. */
    val summaryOnly: Boolean,
    val deductionsCents: Long,
    val scheduleCProfitCents: Long,
    val seEarningsCents: Long,
    val oasdiCents: Long,
    val medicareCents: Long,
    val addlMedicareCents: Long,
    /** OASDI + Medicare + Additional Medicare. */
    val seTaxCents: Long,
    val halfSeDeductionCents: Long,
    val standardDeductionCents: Long,
    val taxableIncomeCents: Long,
    val federalIncomeTaxCents: Long,
    val totalEstimatedTaxCents: Long,
)

/**
 * Shared federal estimate (Schedule C + Schedule SE + 1040 brackets), identical on iOS and
 * checked by `tax_engine_vectors_v1.json`. Not included: QBI, credits, state tax, other income.
 */
object TaxEngine {
    private const val BP = 10_000L
    private const val SE_SHARE_BP = 9_235L
    private const val OASDI_BP = 1_240L
    private const val MEDICARE_BP = 290L
    private const val ADDL_MEDICARE_BP = 90L
    private const val SE_MIN_EARNINGS_CENTS = 40_000L

    /** round(a × num / den) half-up, for a ≥ 0. */
    fun mulHalfUp(a: Long, num: Long, den: Long): Long = (a * num + den / 2) / den

    fun estimate(input: TaxInput): TaxResult {
        val table = TaxTables.tableFor(input.year, input.filingStatus)
        val latest = input.year > TaxTables.latestYear
        val deductions = input.fuelCents + input.maintenanceCents + input.otherExpensesCents
        if (input.driverType == DriverType.COMPANY_W2) {
            return TaxResult(
                tableYear = table.year, usesLatestTable = latest, summaryOnly = true,
                deductionsCents = 0L, scheduleCProfitCents = 0L, seEarningsCents = 0L, oasdiCents = 0L,
                medicareCents = 0L, addlMedicareCents = 0L, seTaxCents = 0L, halfSeDeductionCents = 0L,
                standardDeductionCents = table.standardDeductionCents, taxableIncomeCents = 0L,
                federalIncomeTaxCents = 0L, totalEstimatedTaxCents = 0L,
            )
        }
        val profit = (input.incomeCents - deductions - input.perDiemCents).coerceAtLeast(0L)
        val se = mulHalfUp(profit, SE_SHARE_BP, BP)
        val seApplies = se >= SE_MIN_EARNINGS_CENTS
        val oasdi = if (seApplies) mulHalfUp(minOf(se, table.oasdiWageBaseCents), OASDI_BP, BP) else 0L
        val medicare = if (seApplies) mulHalfUp(se, MEDICARE_BP, BP) else 0L
        val base = oasdi + medicare
        // Half of OASDI + Medicare only; the 0.9% Additional Medicare is never deductible.
        val halfSe = mulHalfUp(base, 1L, 2L)
        val addl = if (seApplies) {
            mulHalfUp((se - table.addlMedicareThresholdCents).coerceAtLeast(0L), ADDL_MEDICARE_BP, BP)
        } else {
            0L
        }
        val taxable = (profit - halfSe - table.standardDeductionCents).coerceAtLeast(0L)
        val federal = bracketTaxCents(taxable, table.brackets)
        val seTax = base + addl
        return TaxResult(
            tableYear = table.year, usesLatestTable = latest, summaryOnly = false,
            deductionsCents = deductions, scheduleCProfitCents = profit, seEarningsCents = se,
            oasdiCents = oasdi, medicareCents = medicare, addlMedicareCents = addl, seTaxCents = seTax,
            halfSeDeductionCents = halfSe, standardDeductionCents = table.standardDeductionCents,
            taxableIncomeCents = taxable, federalIncomeTaxCents = federal, totalEstimatedTaxCents = seTax + federal,
        )
    }

    /** Progressive brackets: Σ portion × rate, rounded half-up once at the end. */
    fun bracketTaxCents(taxableCents: Long, brackets: List<TaxBracket>): Long {
        var acc = 0L
        var lower = 0L
        for (b in brackets) {
            if (taxableCents <= lower) break
            val upper = b.upToCents ?: Long.MAX_VALUE
            acc += (minOf(taxableCents, upper) - lower) * b.rateBp
            lower = upper
        }
        return mulHalfUp(acc, 1L, BP)
    }

    // --- Per diem ---------------------------------------------------------------------------

    /** IRS special transportation M&IE rate went from $69 to $80 on this date (Notice 2024-68). */
    val PER_DIEM_RATE_CHANGE: LocalDate = LocalDate.parse("2024-10-01")
    const val PER_DIEM_OLD_CENTS = 6_900L
    const val PER_DIEM_CURRENT_CENTS = 8_000L
    private const val PER_DIEM_DEDUCTIBLE_BP = 8_000L

    /** Full daily rate for [date]. */
    fun perDiemRateCents(date: LocalDate): Long {
        val beforeChange = date.isBefore(PER_DIEM_RATE_CHANGE)
        return if (beforeChange) PER_DIEM_OLD_CENTS else PER_DIEM_CURRENT_CENTS
    }

    /** DOT hours-of-service drivers deduct 80%: $55.20 before Oct 1 2024, $64.00 after. */
    fun perDiemDeductibleCents(date: LocalDate): Long = mulHalfUp(perDiemRateCents(date), PER_DIEM_DEDUCTIBLE_BP, BP)

    data class PerDiemTotals(val days: Int, val fullCents: Long, val deductibleCents: Long)

    fun perDiemTotals(dates: Collection<LocalDate>): PerDiemTotals {
        val unique = dates.toSet()
        return PerDiemTotals(
            days = unique.size,
            fullCents = unique.sumOf { perDiemRateCents(it) },
            deductibleCents = unique.sumOf { perDiemDeductibleCents(it) },
        )
    }

    /** One load's on-duty interval (pickup through its own finish). */
    data class DutyInterval(val start: LocalDate, val end: LocalDate)

    /**
     * On-duty days of [year]: each interval from pickup through min(own finish, next pickup), never
     * after [today], every calendar day once, then clipped to Jan 1–Dec 31. Intervals come from all
     * loads that overlap the year, never from the reporting week-year.
     */
    fun perDiemDays(intervals: List<DutyInterval>, year: Int, today: LocalDate): Set<LocalDate> {
        val ordered = intervals.sortedBy { it.start }
        val first = LocalDate.of(year, 1, 1)
        val last = first.plusYears(1).minusDays(1)
        val out = HashSet<LocalDate>()
        for ((i, iv) in ordered.withIndex()) {
            if (iv.start.isAfter(today)) continue
            val own = if (iv.end.isBefore(iv.start)) iv.start else iv.end
            val next = ordered.getOrNull(i + 1)?.start
            val finish = if (next != null && next.isAfter(iv.start) && next.isBefore(own)) next else own
            val stop = minOf(finish, today, last)
            var day = maxOf(iv.start, first)
            while (!day.isAfter(stop)) {
                out += day
                day = day.plusDays(1)
            }
        }
        return out
    }
}
