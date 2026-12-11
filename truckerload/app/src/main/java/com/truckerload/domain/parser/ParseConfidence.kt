@file:Suppress(
    "ktlint",
    "MagicNumber",
    "ReturnCount",
    "MaxLineLength",
    "CyclomaticComplexMethod",
)

package com.truckerload.domain.parser

import kotlin.math.abs
import kotlin.math.max

/**
 * One decision for every parser.
 *
 * At or above [AUTO_ACCEPT_MIN] the field is filled and left alone.
 * Below that the field is still filled, but the driver should see a
 * "please check" prompt and the uncertain fields are named.
 * [ReviewDecision.REJECT] means there is nothing safe to fill.
 *
 * Confidence comes from a cross-check (gallons × price against total,
 * subtotal + tax − discount against total, gross − deductions against net),
 * not from a hard-coded "high".
 */
object ParseConfidence {
    const val AUTO_ACCEPT_MIN = 0.85
    const val PLEASE_CHECK = "Please check the highlighted fields."

    fun decide(confidence: Double, hasParsedValue: Boolean, hardReject: Boolean = false): ReviewDecision {
        if (hardReject || !hasParsedValue || confidence.isNaN()) return ReviewDecision.REJECT
        return if (confidence >= AUTO_ACCEPT_MIN) ReviewDecision.AUTO_ACCEPT else ReviewDecision.NEEDS_REVIEW
    }

    fun assess(
        confidence: Double,
        hasParsedValue: Boolean,
        uncertainFields: List<String> = emptyList(),
        warnings: List<String> = emptyList(),
        hardReject: Boolean = false,
    ): ParseAssessment {
        if (!confidence.isFinite()) {
            return ParseAssessment(
                confidence = 0.0,
                decision = ReviewDecision.REJECT,
                uncertainFields = uncertainFields,
                warnings = warnings,
            )
        }
        val clamped = confidence.coerceIn(0.0, 1.0)
        val scored = decide(clamped, hasParsedValue, hardReject)
        val decision = if (uncertainFields.isNotEmpty() && scored == ReviewDecision.AUTO_ACCEPT) {
            ReviewDecision.NEEDS_REVIEW
        } else {
            scored
        }
        return ParseAssessment(
            confidence = if (hasParsedValue) clamped else 0.0,
            decision = decision,
            uncertainFields = if (decision == ReviewDecision.AUTO_ACCEPT) emptyList() else uncertainFields,
            warnings = warnings,
        )
    }
}

enum class ReviewDecision {
    AUTO_ACCEPT,
    NEEDS_REVIEW,
    REJECT,
}

data class ParseAssessment(
    val confidence: Double,
    val decision: ReviewDecision,
    val uncertainFields: List<String>,
    val warnings: List<String>,
)

enum class CrossCheckBand { EXACT, SOFT, MISMATCH }

/**
 * Shared arithmetic for receipt and settlement cross-checks.
 * Exact: within 10 cents or 0.5%. Soft: within $1 or 2%.
 */
object AmountCrossCheck {
    fun band(actual: Double, expected: Double): CrossCheckBand {
        val gap = abs(actual - expected)
        val scale = abs(expected)
        if (gap <= max(0.10, scale * 0.005)) return CrossCheckBand.EXACT
        if (gap <= max(1.00, scale * 0.02)) return CrossCheckBand.SOFT
        return CrossCheckBand.MISMATCH
    }

    /** Confidence for `left * right` against [total]. Missing inputs stay below auto-accept. */
    fun productConfidence(left: Double?, right: Double?, total: Double?): Double {
        if (left == null || right == null || total == null) return 0.45
        if (left <= 0.0 || right <= 0.0 || total == 0.0) return 0.35
        return when (band(left * right, total)) {
            CrossCheckBand.EXACT -> 0.97
            CrossCheckBand.SOFT -> 0.72
            CrossCheckBand.MISMATCH -> 0.40
        }
    }

    /** Confidence for subtotal + tax − discount against [total]. */
    fun sumConfidence(subtotal: Double?, tax: Double?, discount: Double?, total: Double?): Double {
        if (subtotal == null || total == null) return 0.45
        // A discount read as "($5.00)" is -5.00. It is subtracted once either way.
        val expected = subtotal + (tax ?: 0.0) - abs(discount ?: 0.0)
        return when (band(expected, total)) {
            CrossCheckBand.EXACT -> 0.96
            CrossCheckBand.SOFT -> 0.70
            CrossCheckBand.MISMATCH -> 0.38
        }
    }

    /** Confidence for gross − deductions against net. Net above gross is a mismatch. */
    fun netConfidence(gross: Double?, deductions: Double?, net: Double?): Double {
        if (gross == null || net == null) return 0.50
        if (net > gross + 0.02) return 0.30
        val expected = gross - abs(deductions ?: 0.0)
        return when (band(expected, net)) {
            CrossCheckBand.EXACT -> 0.97
            CrossCheckBand.SOFT -> 0.74
            CrossCheckBand.MISMATCH -> 0.36
        }
    }
}
