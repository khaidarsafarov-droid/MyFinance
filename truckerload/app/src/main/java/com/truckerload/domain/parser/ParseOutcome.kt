package com.truckerload.domain.parser

import com.truckerload.domain.model.Load

/**
 * Typed parse result for the add-load screen and the Telegram bot.
 * [LoadParsingEngine.parse] stays a [Result] of loads for existing callers.
 */
sealed interface ParseOutcome {
    /** Clean recognition; safe to auto-save. */
    @Suppress("MaxLineLength")
    data class Ready(val loads: List<Load>, val review: LoadReview, val wasTruncated: Boolean = false) : ParseOutcome

    /** Recognized, but anomalies (RPM, swapped dates, low confidence) need a check. */
    @Suppress("MaxLineLength")
    data class NeedsReview(val loads: List<Load>, val draft: LoadDraftFields, val completeness: LoadCompleteness, val review: LoadReview) :
        ParseOutcome

    /** Looks like a load but required fields are missing. */
    @Suppress("MaxLineLength")
    data class Incomplete(val draft: LoadDraftFields, val completeness: LoadCompleteness, val hint: PasteParseGap) : ParseOutcome

    /** Valid text that is not a load (receipt, paycheck, or chat noise). */
    data class Unrecognized(val hint: PasteParseGap) : ParseOutcome

    /** Rejected before parsing (empty OCR, binary garbage, oversized). */
    data class Rejected(val reason: ParseInputSanitizer.RejectReason) : ParseOutcome
}
