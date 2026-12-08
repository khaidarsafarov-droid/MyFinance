package com.truckerload.domain.maintenance

import com.truckerload.domain.model.MaintenanceArchiveEntry
import java.time.LocalDate

/** Year and month totals, plus maintenance dollars per journal mile. */
data class MaintenanceCostSummary(
    val yearCents: Long,
    val monthCents: Long,
    val yearMiles: Double,
) {
    val dollarsPerMile: Double
        get() = if (yearMiles <= 0.0) 0.0 else MaintenanceCostSummaries.dollars(yearCents) / yearMiles
}

object MaintenanceCostSummaries {
    private const val CENTS_PER_DOLLAR = 100.0

    fun dollars(cents: Long): Double = cents / CENTS_PER_DOLLAR

    fun from(
        entries: List<MaintenanceArchiveEntry>,
        today: LocalDate,
        yearMiles: Double,
    ): MaintenanceCostSummary {
        val yearPrefix = "%04d-".format(today.year)
        val monthPrefix = "%04d-%02d".format(today.year, today.monthValue)
        val yearCents = entries.filter { it.serviceDate.startsWith(yearPrefix) }.sumOf { it.amount.cents }
        val monthCents = entries.filter { it.serviceDate.startsWith(monthPrefix) }.sumOf { it.amount.cents }
        return MaintenanceCostSummary(yearCents, monthCents, yearMiles)
    }
}
