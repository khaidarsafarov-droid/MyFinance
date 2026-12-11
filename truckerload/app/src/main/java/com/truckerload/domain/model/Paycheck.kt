package com.truckerload.domain.model

import com.truckerload.domain.money.Money

data class Paycheck(
    val id: Int,
    val weekNumber: Int,
    val year: Int,
    val weekLabel: String,
    val weekStartDate: String,
    val weekEndDate: String,
    val driverName: String?,
    val grossAmount: Money?,
    val netAmount: Money,
    val rawExtractedText: String,
    val sourceFileName: String?,
    /** Sync / last-write timestamp. Bumped on every save; never shown as the pay date. */
    val addedAt: Long,
    /** App-private relative path such as `paychecks/uuid.pdf`, if the original was copied. */
    val sourceFilePath: String? = null,
    /** Carrier / company that paid. */
    val company: String? = null,
    val notes: String? = null,
    /** Deposit (pay) date picked by the driver, epoch ms. 0 = unknown (older rows): use [addedAt]. */
    val depositDate: Long = 0L,
    /** Total deductions printed on the statement (or typed). */
    val deductions: Money? = null,
    /** Miles on the statement. */
    val miles: Double? = null,
    /** Statement (settlement) date, epoch ms at 12:00 UTC of that calendar day. */
    val settlementDate: Long? = null,
) {
    /** The date shown as "Paid …": the stored deposit date, else the legacy timestamp. */
    val payDateMillis: Long get() = depositDate.takeIf { it > 0L } ?: addedAt

    val hasAttachment: Boolean get() = !sourceFileName.isNullOrBlank() || !sourceFilePath.isNullOrBlank()
}
