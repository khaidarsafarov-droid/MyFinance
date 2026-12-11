package com.truckerload.domain.finance

/**
 * Plain inputs for [FinanceMetrics]. Money is integer cents; business dates are local
 * `yyyy-MM-dd` strings. Instants (createdAt, updatedAt, addedAt) never drive periods.
 */
data class FinLoad(
    val id: String,
    val tripId: String,
    /** Pickup / load date (`yyyy-MM-dd`). */
    val loadDate: String,
    /** Actual finish, else last delivery date; null falls back to [loadDate]. */
    val deliveryDate: String?,
    val rateCents: Long,
    val loadedMiles: Double,
    val deadheadMiles: Double = 0.0,
    val penaltiesCents: Long = 0L,
) {
    /** The load's own business date: delivery when known, else load date. */
    val businessDate: String get() = deliveryDate?.takeIf { it.isNotBlank() } ?: loadDate
    val miles: Double get() = loadedMiles + deadheadMiles
}

@Suppress("MaxLineLength")
data class FinFuel(val id: String, val fillDate: String, val addedAtMs: Long = 0L, val totalCents: Long, val gallons: Double? = null)

data class FinExpense(
    val id: String,
    val date: String,
    val amountCents: Long,
    val category: ExpenseCategory = ExpenseCategory.OTHER,
    val reimbStatus: ReimbStatus = ReimbStatus.NONE,
    val loadId: String? = null,
)

data class FinMaintenance(val id: String, val serviceDate: String, val amountCents: Long)

/**
 * Paycheck placed by its work-week END date (salary spec).
 * [depositDate] / [settlementDate] are `yyyy-MM-dd` or null. Taxes put a paycheck in the year of
 * deposit, else settlement, else [weekEndDate] (cash basis); Salary and My numbers keep [weekEndDate].
 */
data class FinPaycheck(
    val id: String,
    val weekEndDate: String,
    val netCents: Long,
    val grossCents: Long? = null,
    val depositDate: String? = null,
    val settlementDate: String? = null,
) {
    val taxDate: String
        get() = depositDate?.takeIf { it.isNotBlank() }
            ?: settlementDate?.takeIf { it.isNotBlank() }
            ?: weekEndDate
}

data class FinanceRecords(
    val loads: List<FinLoad> = emptyList(),
    val fuel: List<FinFuel> = emptyList(),
    val expenses: List<FinExpense> = emptyList(),
    val maintenance: List<FinMaintenance> = emptyList(),
    val paychecks: List<FinPaycheck> = emptyList(),
) {
    /** True when any fuel, expense or maintenance record exists (net is meaningful). */
    val hasCostRecords: Boolean get() = fuel.isNotEmpty() || expenses.isNotEmpty() || maintenance.isNotEmpty()

    val isEmpty: Boolean get() = loads.isEmpty() && fuel.isEmpty() && paychecks.isEmpty() && !hasCostRecords

    /** Every business date across all records, for "All" windows and year pickers. */
    fun allDates(): List<String> = loads.map { it.businessDate } + fuel.map { it.fillDate } + expenses.map { it.date } +
        maintenance.map { it.serviceDate } + paychecks.map { it.weekEndDate }
}

/** Other-expense categories; storage key is [key]. Unknown / legacy = [OTHER]. */
enum class ExpenseCategory(val key: String) {
    TOLLS("tolls"),
    SCALES("scales"),
    PARKING("parking"),
    LUMPER("lumper"),
    WASH("wash"),
    SUPPLIES("supplies"),
    SHOWERS("showers"),
    OTHER("other"),
    ;

    companion object {
        fun fromKey(raw: String?): ExpenseCategory = entries.firstOrNull { it.key == raw?.trim()?.lowercase() } ?: OTHER
    }
}

/** Reimbursement status; only [NONE] is an operating (out-of-pocket) cost. Unknown = [NONE]. */
enum class ReimbStatus(val key: String) {
    NONE("none"),
    PENDING("pending"),
    REIMBURSED("reimbursed"),
    ;

    companion object {
        fun fromKey(raw: String?): ReimbStatus = entries.firstOrNull { it.key == raw?.trim()?.lowercase() } ?: NONE
    }
}
