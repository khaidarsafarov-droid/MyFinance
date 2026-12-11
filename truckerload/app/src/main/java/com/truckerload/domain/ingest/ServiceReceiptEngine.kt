package com.truckerload.domain.ingest

import com.truckerload.domain.finance.ExpenseCategory
import com.truckerload.domain.parser.FieldConfidence
import com.truckerload.domain.parser.ServiceReceiptTextParser

/** Shop or road receipts that are not fuel: a repair bill or a misc expense (tolls, lumper, scales…). */
enum class ServiceKind { MAINTENANCE, EXPENSE }

/** One reading of a service receipt, keyed like [ReceiptReading] so both apps compare exact strings. */
data class ServiceReading(
    val kind: ServiceKind,
    val fields: Map<String, String> = emptyMap(),
    val confidence: Map<String, FieldConfidence> = emptyMap(),
) {
    operator fun get(key: String): String? = fields[key]
}

/**
 * Stage 4 of the camera plan, shared with iOS `ServiceReceiptEngine` and checked by the same
 * `service_vectors.json` on both sides.
 *
 * Field keys: `totalCents` (Grand Total / Amount Due wins over line items), `date` (yyyy-MM-dd),
 * `vendor`, and for expenses `category` ([ExpenseCategory] key) plus `reimbursable` ("true" for a
 * lumper receipt, which the broker usually pays back).
 */
object ServiceReceiptEngine {
    private const val ISO_DAY_LENGTH = 10

    private val categoryRules: List<Pair<ExpenseCategory, Regex>> = listOf(
        ExpenseCategory.LUMPER to Regex(
            """\blumper|unload(?:ing)?\s*(?:fee|service)|capstone|\bNFI\b|грузчик|разгрузк""",
            RegexOption.IGNORE_CASE,
        ),
        ExpenseCategory.TOLLS to Regex(
            """\btolls?\b|e-?z\s*-?pass|turnpike|thruway|i-?pass|sunpass|peach\s*pass|toll\s*plaza|платн""",
            RegexOption.IGNORE_CASE,
        ),
        ExpenseCategory.SCALES to Regex(
            """cat\s*scale|scale\s*ticket|certified\s*(?:weight|scale)|\bweigh(?:t)?\s*(?:ticket|station)|взвеш""",
            RegexOption.IGNORE_CASE,
        ),
        ExpenseCategory.WASH to Regex("""truck\s*wash|blue\s*beacon|\bwash\b|мойк""", RegexOption.IGNORE_CASE),
        ExpenseCategory.SHOWERS to Regex("""\bshowers?\b|душ""", RegexOption.IGNORE_CASE),
        ExpenseCategory.PARKING to Regex(
            """parking|reserve\s*-?\s*it|park\s*my\s*truck|truck\s*smart|стоянк|парковк""",
            RegexOption.IGNORE_CASE,
        ),
    )

    fun read(text: String, kind: ServiceKind): ServiceReading {
        val clean = ReceiptParsingEngine.foldDigitO(text)
        if (clean.isBlank()) return ServiceReading(kind)
        val fields = linkedMapOf<String, String>()
        val confidence = linkedMapOf<String, FieldConfidence>()
        fun set(key: String, value: String?, level: FieldConfidence) {
            if (value.isNullOrEmpty()) return
            fields[key] = value
            confidence[key] = level
        }
        val parsed = ServiceReceiptTextParser.parse(clean, defaultDate = "")
        val labeled = ServiceReceiptTextParser.labeledTotal(clean)
        val total = labeled ?: parsed.amount
        val totalLevel = if (labeled != null) FieldConfidence.HIGH else FieldConfidence.MEDIUM
        set("totalCents", total?.let(ReceiptParsingEngine::cents), totalLevel)
        set("date", parsed.date?.take(ISO_DAY_LENGTH), FieldConfidence.HIGH)
        set("vendor", parsed.serviceName?.trim(), FieldConfidence.MEDIUM)
        if (kind == ServiceKind.EXPENSE) {
            val category = category(clean)
            set("category", category?.key, FieldConfidence.MEDIUM)
            if (category == ExpenseCategory.LUMPER) set("reimbursable", "true", FieldConfidence.MEDIUM)
        }
        return ServiceReading(kind, fields.toMap(), confidence.toMap())
    }

    /** First matching expense category. Lumper goes first because it also sets the reimbursement hint. */
    fun category(text: String): ExpenseCategory? = categoryRules.firstOrNull { it.second.containsMatchIn(text) }?.first
}
