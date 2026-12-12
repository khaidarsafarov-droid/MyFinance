package com.truckerload.domain.model

import com.truckerload.domain.finance.FinanceDates
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.UnitPrice
import java.time.LocalTime
import java.time.ZoneId

data class Diesel(
    val id: Int,
    val weekNumber: Int,
    val year: Int,
    val weekLabel: String,
    val weekStartDate: String,
    val weekEndDate: String,
    val totalAmount: Money,
    val gallons: Double?,
    val pricePerGallon: UnitPrice?,
    /** Pump / rack price paid after fleet discount; null when unknown or no discount. */
    val discountPricePerGallon: UnitPrice? = null,
    val location: String?,
    val rawExtractedText: String,
    val sourceFileName: String?,
    val addedAt: Long,
    /** Fill (business) date `yyyy-MM-dd`; drives journal day, week, year and periods. */
    val fillDate: String = "",
    /** Receipt image or PDF file name; null = none. Nullable so older backups (no field) read cleanly. */
    val receiptFileName: String? = null,
    val printedTotalCents: Long? = null,
    val printedPricePerGallonMills: Long? = null,
) {
    /** Own business date: [fillDate], or (legacy rows only) the local date of [addedAt]. */
    val businessDate: String
        get() = FinanceDates.parseIso(fillDate)?.toString() ?: FinanceDates.localDateOf(addedAt)

    /** Local noon of [businessDate], for week math that takes a timestamp. Never [addedAt] alone. */
    val fillMillis: Long
        get() = FinanceDates.parseIso(businessDate)
            ?.atTime(LocalTime.NOON)?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
            ?: addedAt

    /** Dollars saved vs list price when gallons + both prices are present. */
    val savingsAmount: Money?
        get() = DieselPurchaseMath.savings(
            gallons = gallons,
            pricePerGallon = pricePerGallon,
            discountPricePerGallon = discountPricePerGallon,
        )
}
