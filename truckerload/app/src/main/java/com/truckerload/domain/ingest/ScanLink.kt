package com.truckerload.domain.ingest

/**
 * Which record a saved scan belongs to (`scans.linkedEntityType` / `linkedEntityId`). The keys are
 * stored as text and shared with iOS `ScanLink`, so a backup links the same way on both phones.
 */
enum class ScanLinkType(val key: String) {
    LOAD("load"),
    DIESEL("diesel"),
    PAYCHECK("paycheck"),
    MAINTENANCE("maintenance"),
    EXPENSE("expense"),
    ;

    companion object {
        fun fromKey(raw: String?): ScanLinkType? = entries.firstOrNull { it.key == raw?.trim()?.lowercase() }
    }
}

/** Expense form values read from a scanned receipt ([ServiceReceiptEngine], kind EXPENSE). */
data class ExpenseScanSeed(
    val totalCents: Long?,
    val date: String?,
    val vendor: String?,
    val categoryKey: String?,
    /** A lumper receipt: the broker usually pays it back, so it starts as "Pending reimbursement". */
    val reimbursable: Boolean,
) {
    companion object {
        fun from(text: String): ExpenseScanSeed {
            val reading = ServiceReceiptEngine.read(text, ServiceKind.EXPENSE)
            return ExpenseScanSeed(
                totalCents = reading["totalCents"]?.toLongOrNull()?.takeIf { it > 0 },
                date = reading["date"],
                vendor = reading["vendor"],
                categoryKey = reading["category"],
                reimbursable = reading["reimbursable"] == "true",
            )
        }
    }
}

/** Repair visit values read from a scanned shop invoice ([ServiceReceiptEngine], kind MAINTENANCE). */
data class MaintenanceScanSeed(val totalCents: Long?, val date: String?, val vendor: String?) {
    companion object {
        fun from(text: String): MaintenanceScanSeed {
            val reading = ServiceReceiptEngine.read(text, ServiceKind.MAINTENANCE)
            return MaintenanceScanSeed(
                totalCents = reading["totalCents"]?.toLongOrNull()?.takeIf { it > 0 },
                date = reading["date"],
                vendor = reading["vendor"],
            )
        }
    }
}
