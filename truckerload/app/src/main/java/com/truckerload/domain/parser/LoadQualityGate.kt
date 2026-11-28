package com.truckerload.domain.parser

import com.truckerload.domain.model.Load
import java.time.LocalDate

/**
 * Combines completeness and review flags into a [ParseOutcome].
 */
object LoadQualityGate {
    /** Flags that make Telegram auto-save unsafe without a driver confirmation. */
    private val blockingFlags = setOf(
        ReviewFlag.RPM_LOW,
        ReviewFlag.RPM_HIGH,
        ReviewFlag.PICKUP_AFTER_DELIVERY,
    )

    fun evaluate(
        cleanText: String,
        loads: List<Load>,
        wasTruncated: Boolean,
        today: LocalDate = LocalDate.now(),
    ): ParseOutcome {
        val primary = loads.firstOrNull()
        val draft = primary?.let { LoadDraftFields.fromLoad(it) }
        val completeness = draft?.let { LoadCompletenessChecker.of(it) }
        val review = draft?.let { LoadReviewAnalyzer.analyze(cleanText, it, today) }
        val hasBlockingFlag = review?.flags.orEmpty().any { it in blockingFlags }
        val criticalLowConf = review != null && LoadField.RATE in review.lowConfidence
        return when {
            primary == null || draft == null || review == null ->
                ParseOutcome.Unrecognized(PasteParseHint.of(cleanText))
            completeness == null || !completeness.canSave -> ParseOutcome.Incomplete(
                draft = draft,
                completeness = completeness ?: LoadCompletenessChecker.of(draft),
                hint = PasteParseHint.of(cleanText),
            )
            !hasBlockingFlag && !criticalLowConf -> ParseOutcome.Ready(
                loads = loads,
                review = review,
                wasTruncated = wasTruncated,
            )
            else -> ParseOutcome.NeedsReview(
                loads = loads,
                draft = draft,
                completeness = completeness,
                review = review,
            )
        }
    }
}
