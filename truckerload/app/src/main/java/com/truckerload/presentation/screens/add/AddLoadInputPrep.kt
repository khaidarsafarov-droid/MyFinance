package com.truckerload.presentation.screens.add

import com.truckerload.domain.parser.ParseInputSanitizer

/** Bounds and cleans text before it is parsed or written into the add-load draft. */
internal object AddLoadInputPrep {
    fun cap(raw: String): String {
        val maxChars = ParseInputSanitizer.MAX_SINGLE_DOC_CHARS
        return if (raw.length <= maxChars) raw else raw.substring(0, maxChars)
    }

    fun cleanOrNull(raw: String): String? {
        val sanitized = ParseInputSanitizer.sanitize(cap(raw))
        return (sanitized as? ParseInputSanitizer.SanitizeResult.Clean)?.text
    }
}
