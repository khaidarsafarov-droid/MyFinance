package com.truckerload.domain.ingest

import com.truckerload.domain.model.ScanDocumentCategory
import com.truckerload.domain.parser.FieldConfidence

/** Badge next to a recognized field on the review screen. */
enum class ReviewBadge {
    /** Read from a label on the document: emerald check. */
    CONFIRMED,

    /** Inferred or unlabeled: amber "Check". */
    CHECK,

    /** Required for this entry but not found: red "Not found". */
    MISSING,
}

data class ReviewField(val key: String, val value: String?, val badge: ReviewBadge)

/**
 * What the unified review screen shows for a scan: the business date first, then the money
 * fields, each with a badge. Shared with iOS `ScanReview`; both apps run the same cases.
 */
data class ScanReview(
    val kind: ReceiptKind,
    /** `fill_date` (diesel), `delivery_date` (load) or `week_ending` (paycheck); null for other papers. */
    val dateRole: String?,
    val fields: List<ReviewField>,
) {
    val missing: List<String> get() = fields.filter { it.badge == ReviewBadge.MISSING }.map { it.key }

    /** A pill: the date came only from the pickup line, so the driver should confirm the delivery date. */
    val needsDeliveryConfirm: Boolean get() = fields.any { it.key == "pickupOnly" && it.value == "true" }

    /** The business day the entry would be saved under (fill date, delivery date or week ending). */
    val businessDate: String? get() = fields.firstOrNull { it.key == "date" || it.key == "weekEndDate" }?.value

    /** The amount the duplicate guard compares: diesel total or paycheck net, in cents. */
    val amountCents: Long?
        get() = fields.firstOrNull { it.key == "totalCents" || it.key == "netCents" }?.value?.toLongOrNull()

    companion object {
        private val layout: Map<ReceiptKind, List<Pair<String, Boolean>>> = mapOf(
            ReceiptKind.DIESEL to listOf(
                "date" to true,
                "totalCents" to true,
                "gallonsMilli" to false,
                "ppgMilli" to false,
            ),
            ReceiptKind.LOAD to listOf("date" to true),
            ReceiptKind.PAYCHECK to listOf("weekEndDate" to true, "grossCents" to false, "netCents" to true),
        )

        private val dateRoles = mapOf(
            ReceiptKind.DIESEL to "fill_date",
            ReceiptKind.LOAD to "delivery_date",
            ReceiptKind.PAYCHECK to "week_ending",
        )

        fun kindFor(category: ScanDocumentCategory): ReceiptKind = when (category) {
            ScanDocumentCategory.LOAD -> ReceiptKind.LOAD
            ScanDocumentCategory.DIESEL -> ReceiptKind.DIESEL
            ScanDocumentCategory.PAYCHECK -> ReceiptKind.PAYCHECK
            else -> ReceiptKind.UNKNOWN
        }

        fun of(reading: ReceiptReading): ScanReview {
            val kind = if (reading.kind == ReceiptKind.DEF) ReceiptKind.DIESEL else reading.kind
            val rows = layout[kind].orEmpty().map { (key, required) ->
                val value = reading[key]
                val badge = when {
                    value == null && required -> ReviewBadge.MISSING
                    value == null -> ReviewBadge.CHECK
                    reading.confidence[key] == FieldConfidence.HIGH -> ReviewBadge.CONFIRMED
                    else -> ReviewBadge.CHECK
                }
                ReviewField(key, value, badge)
            }
            val pickupOnly = reading["pickupOnly"]?.let { listOf(ReviewField("pickupOnly", it, ReviewBadge.CHECK)) }
            return ScanReview(kind, dateRoles[kind], rows + pickupOnly.orEmpty())
        }
    }
}
