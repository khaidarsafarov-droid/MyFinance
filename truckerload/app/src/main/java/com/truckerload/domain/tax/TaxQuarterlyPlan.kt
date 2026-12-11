package com.truckerload.domain.tax

import java.time.LocalDate

/** How the yearly target for 1040-ES payments is set; storage key is [key]. */
enum class QuarterlyMode(val key: String) {
    /** Target = this year's estimate from the data so far. */
    ACTUAL_YTD("actual_ytd"),

    /** Target = last year's total tax (110% when last year's AGI was over $150,000). */
    SAFE_HARBOR("safe_harbor"),
    ;

    companion object {
        fun fromKey(raw: String?): QuarterlyMode {
            val key = raw?.trim()?.lowercase()
            return entries.firstOrNull { it.key == key } ?: ACTUAL_YTD
        }
    }
}

/** One recorded 1040-ES payment. [paidDate] is `yyyy-MM-dd`. */
data class TaxPayment(
    val id: String,
    val taxYear: Int,
    val quarter: Int,
    val amountCents: Long,
    val paidDate: String,
    val confirmationNote: String = "",
)

enum class QuarterStatus { PAID, DUE, PAST_DUE, UPCOMING, NOT_REQUIRED }

data class QuarterPlan(
    val quarter: Int,
    val dueDate: LocalDate,
    /** Equal share of the target: cum(q) − cum(q−1). */
    val installmentCents: Long,
    /** Payments recorded for this quarter. */
    val paidCents: Long,
    /** Catch-up amount still owed by this due date: max(0, cum(q) − paid in quarters 1..q). */
    val owedCents: Long,
    val status: QuarterStatus,
)

data class QuarterlyPlan(
    val taxYear: Int,
    val mode: QuarterlyMode,
    val targetCents: Long,
    val paidCents: Long,
    val remainingCents: Long,
    /** Target under $1,000: IRS charges no underpayment penalty, so no payment is required. */
    val notRequired: Boolean,
    /** Safe harbor chosen but last year's tax was never entered. */
    val missingPriorYear: Boolean,
    val quarters: List<QuarterPlan>,
)

/** Shared with iOS; cases in `tax_engine_vectors_v1.json` (op `quarterlyPlan`). */
object TaxQuarterlyPlanner {
    const val NO_PAYMENT_THRESHOLD_CENTS = 100_000L
    private const val HIGH_AGI_PERCENT = 110L
    private const val PERCENT = 100L
    private const val QUARTERS = 4L
    private val QUARTER_RANGE = 1..QUARTERS.toInt()

    fun target(mode: QuarterlyMode, ytdTaxCents: Long, priorYearTaxCents: Long?, priorYearHighAgi: Boolean): Long {
        if (mode == QuarterlyMode.ACTUAL_YTD) return ytdTaxCents.coerceAtLeast(0L)
        val percent = if (priorYearHighAgi) HIGH_AGI_PERCENT else PERCENT
        return TaxEngine.mulHalfUp((priorYearTaxCents ?: 0L).coerceAtLeast(0L), percent, PERCENT)
    }

    @Suppress("LongParameterList")
    fun plan(
        taxYear: Int,
        mode: QuarterlyMode,
        ytdTaxCents: Long,
        priorYearTaxCents: Long?,
        priorYearHighAgi: Boolean,
        payments: List<TaxPayment>,
        today: LocalDate,
    ): QuarterlyPlan {
        val target = target(mode, ytdTaxCents, priorYearTaxCents, priorYearHighAgi)
        val mine = payments.filter { it.taxYear == taxYear && it.quarter in QUARTER_RANGE }
        val paid = mine.sumOf { it.amountCents }
        val notRequired = target < NO_PAYMENT_THRESHOLD_CENTS
        val cum = (0..QUARTERS.toInt()).map { q -> TaxEngine.mulHalfUp(target, q.toLong(), QUARTERS) }
        val due = QUARTER_RANGE.map { QuarterlyTaxDates.dueDate(taxYear, it) }
        val nextOpen = QUARTER_RANGE.firstOrNull { !due[it - 1].isBefore(today) }
        val quarters = QUARTER_RANGE.map { q ->
            val paidQ = mine.filter { it.quarter == q }.sumOf { it.amountCents }
            val paidThrough = mine.filter { it.quarter <= q }.sumOf { it.amountCents }
            val owed = (cum[q] - paidThrough).coerceAtLeast(0L)
            val status = when {
                notRequired -> QuarterStatus.NOT_REQUIRED
                owed == 0L -> QuarterStatus.PAID
                due[q - 1].isBefore(today) -> QuarterStatus.PAST_DUE
                q == nextOpen -> QuarterStatus.DUE
                else -> QuarterStatus.UPCOMING
            }
            QuarterPlan(q, due[q - 1], cum[q] - cum[q - 1], paidQ, if (notRequired) 0L else owed, status)
        }
        return QuarterlyPlan(
            taxYear = taxYear,
            mode = mode,
            targetCents = target,
            paidCents = paid,
            remainingCents = (target - paid).coerceAtLeast(0L),
            notRequired = notRequired,
            missingPriorYear = mode == QuarterlyMode.SAFE_HARBOR && priorYearTaxCents == null,
            quarters = quarters,
        )
    }
}
