package com.truckerload.domain.tax

/**
 * The driver's tax profile (Room `tax_profile`, backup `taxProfile`).
 * [driverType] null = inferred from the data; [allowNetFallback] null = never decided
 * (then on when a paycheck in the year has no gross).
 */
data class TaxSettings(
    val driverType: DriverType? = null,
    val filingStatus: FilingStatus = FilingStatus.SINGLE,
    val allowNetFallback: Boolean? = null,
    val quarterlyMode: QuarterlyMode = QuarterlyMode.ACTUAL_YTD,
    /** Last year's total federal tax (Form 1040 line 22 + SE tax), cents, keyed by the year it was owed for. */
    val priorYearTaxCentsByYear: Map<Int, Long> = emptyMap(),
    /** True when AGI of that year was over $150,000 (safe harbor becomes 110%). */
    val priorYearHighAgiByYear: Map<Int, Boolean> = emptyMap(),
) {
    /** Prior-year tax used for [taxYear]'s safe harbor (the year before it). */
    fun priorYearTaxFor(taxYear: Int): Long? = priorYearTaxCentsByYear[taxYear - 1]

    fun priorYearHighAgiFor(taxYear: Int): Boolean = priorYearHighAgiByYear[taxYear - 1] == true
}
