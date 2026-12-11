package com.truckerload.data.backup

import androidx.annotation.Keep
import com.truckerload.domain.ratemap.RateMapDirection
import com.truckerload.domain.ratemap.RateMapMilesBasis
import com.truckerload.domain.ratemap.RateMapPeriod
import com.truckerload.domain.ratemap.RateMapPrefs
import com.truckerload.domain.tax.DriverType
import com.truckerload.domain.tax.FilingStatus
import com.truckerload.domain.tax.QuarterlyMode
import com.truckerload.domain.tax.TaxPayment
import com.truckerload.domain.tax.TaxSettings

/** Backup `taxProfile`; same keys on iOS. Maps are keyed by year as a string. */
@Keep
data class BackupTaxProfile(
    val driverType: String? = null,
    val filingStatus: String = FilingStatus.SINGLE.key,
    val allowNetFallbackOnMissingGross: Boolean? = null,
    val quarterlyMode: String = QuarterlyMode.ACTUAL_YTD.key,
    val priorYearTaxCentsByYear: Map<String, Long>? = null,
    val priorYearHighAgiByYear: Map<String, Boolean>? = null,
) {
    fun toSettings() = TaxSettings(
        driverType = DriverType.fromKey(driverType),
        filingStatus = FilingStatus.fromKey(filingStatus),
        allowNetFallback = allowNetFallbackOnMissingGross,
        quarterlyMode = QuarterlyMode.fromKey(quarterlyMode),
        priorYearTaxCentsByYear = byYear(priorYearTaxCentsByYear),
        priorYearHighAgiByYear = byYear(priorYearHighAgiByYear),
    )

    companion object {
        private fun <T> byYear(map: Map<String, T>?): Map<Int, T> {
            val pairs = map.orEmpty().mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to v } }
            return pairs.toMap()
        }

        fun from(s: TaxSettings) = BackupTaxProfile(
            driverType = s.driverType?.key,
            filingStatus = s.filingStatus.key,
            allowNetFallbackOnMissingGross = s.allowNetFallback,
            quarterlyMode = s.quarterlyMode.key,
            priorYearTaxCentsByYear = s.priorYearTaxCentsByYear.mapKeys { it.key.toString() },
            priorYearHighAgiByYear = s.priorYearHighAgiByYear.mapKeys { it.key.toString() },
        )
    }
}

/** Backup `taxPayments[]`. */
@Keep
data class BackupTaxPayment(
    val id: String = "",
    val taxYear: Int = 0,
    val quarter: Int = 0,
    val amountCents: Long = 0L,
    val paidDate: String = "",
    val confirmationNote: String = "",
) {
    fun toPayment() = TaxPayment(id, taxYear, quarter, amountCents, paidDate, confirmationNote)

    val isValid: Boolean
        get() = id.isNotBlank() && quarter in QUARTERS && taxYear > 0 && paidDate.length == ISO_DATE_LENGTH

    companion object {
        private const val ISO_DATE_LENGTH = 10
        private const val MAX_QUARTER = 4
        private val QUARTERS = 1..MAX_QUARTER

        @Suppress("MaxLineLength")
        fun from(p: TaxPayment) = BackupTaxPayment(p.id, p.taxYear, p.quarter, p.amountCents, p.paidDate, p.confirmationNote)
    }
}

/** Backup `rateMapPrefs`. */
@Keep
data class BackupRateMapPrefs(
    val direction: String = RateMapDirection.OUTBOUND.key,
    val period: String = RateMapPeriod.MONTH.key,
    val milesBasis: String = RateMapMilesBasis.ALL_MILES.key,
    val selectedState: String? = null,
) {
    fun toPrefs() = RateMapPrefs(
        direction = RateMapDirection.fromKey(direction),
        period = RateMapPeriod.fromKey(period),
        milesBasis = RateMapMilesBasis.fromKey(milesBasis),
        selectedState = selectedState?.trim()?.uppercase()?.takeIf { it.length == 2 },
    )

    companion object {
        fun from(p: RateMapPrefs): BackupRateMapPrefs {
            val state = p.selectedState
            return BackupRateMapPrefs(p.direction.key, p.period.key, p.milesBasis.key, state)
        }
    }
}
