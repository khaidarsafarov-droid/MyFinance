package com.truckerload.domain.model

data class WeekSummary(
    val weekNumber: Int,
    val year: Int,
    val weekLabel: String,
    val weekStartDate: String,
    val weekEndDate: String,
    val loadsCount: Int,
    val totalLoadRate: Double,
    val totalMiles: Double,
    val paycheckAmount: Double,
    val hasPaycheck: Boolean,
    val dieselAmount: Double,
    val hasDiesel: Boolean,
    /** Est. Operating Net of the week (FinanceMetrics); paychecks are never subtracted. */
    val estOperatingNetCents: Long,
    /** The week has a fuel, expense or maintenance record, so "Est. net" is meaningful. */
    val hasCostRecords: Boolean = false,
)
