package com.truckerload.domain.parser

/**
 * Character-class bodies for place names with Latin diacritics (`Montréal, QC`, `San José, CA`,
 * `Saint-Jérôme, QC`). Latin only on purpose: Cyrillic label words must never become a city.
 */
internal object LatinLetters {
    /** Any Latin letter: ASCII, Latin-1 Supplement (minus × ÷), Latin Extended-A/B. */
    const val LETTER = "A-Za-z\\u00C0-\\u00D6\\u00D8-\\u00F6\\u00F8-\\u024F"

    /** Upper-case Latin letter: ASCII and Latin-1 Supplement capitals (minus ×). */
    const val UPPER = "A-Z\\u00C0-\\u00D6\\u00D8-\\u00DE"
}
