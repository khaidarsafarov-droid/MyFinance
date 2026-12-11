package com.truckerload.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Single-row tax profile (id is always 1). Null [driverType] = inferred from data;
 * null [allowNetFallback] = never decided. Prior-year maps are JSON objects keyed by year.
 */
@Entity(tableName = "tax_profile")
data class TaxProfileEntity(
    @PrimaryKey val id: Int = SINGLE_ROW_ID,
    val driverType: String? = null,
    @ColumnInfo(defaultValue = "single") val filingStatus: String = "single",
    val allowNetFallback: Boolean? = null,
    @ColumnInfo(defaultValue = "actual_ytd") val quarterlyMode: String = "actual_ytd",
    @ColumnInfo(defaultValue = "{}") val priorYearTaxCentsByYear: String = "{}",
    @ColumnInfo(defaultValue = "{}") val priorYearHighAgiByYear: String = "{}",
) {
    companion object {
        const val SINGLE_ROW_ID = 1
    }
}

/** One recorded 1040-ES payment; [paidDate] is `yyyy-MM-dd`. */
@Entity(tableName = "tax_payments", indices = [Index("taxYear")])
data class TaxPaymentEntity(
    @PrimaryKey val id: String,
    val taxYear: Int,
    val quarter: Int,
    val amountCents: Long,
    val paidDate: String,
    @ColumnInfo(defaultValue = "") val confirmationNote: String = "",
)
