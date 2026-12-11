package com.truckerload.domain.ingest

import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** A saved entry the guard compares a fresh scan against: business day `yyyy-MM-dd` and amount in cents. */
data class SavedAmount(val id: String, val date: String, val totalCents: Long)

/**
 * Warns before the same receipt is saved twice (photo taken again, the PDF shared from Telegram
 * after the camera scan). Same rule as iOS `ScanDuplicateGuard`: the exact amount on the same day,
 * or one day apart because a receipt printed after midnight is often logged on the day before.
 */
object ScanDuplicateGuard {
    private const val MAX_DAY_GAP = 1L
    private const val ISO_DAY_LENGTH = 10

    fun find(date: String?, totalCents: Long?, saved: List<SavedAmount>): SavedAmount? {
        val day = parse(date)
        if (day == null || totalCents == null || totalCents <= 0) return null
        return saved
            .filter { it.totalCents == totalCents }
            .mapNotNull { entry -> parse(entry.date)?.let { entry to abs(ChronoUnit.DAYS.between(day, it)) } }
            .filter { (_, gap) -> gap <= MAX_DAY_GAP }
            .minByOrNull { (_, gap) -> gap }
            ?.first
    }

    private fun parse(raw: String?): LocalDate? = try {
        raw?.take(ISO_DAY_LENGTH)?.let(LocalDate::parse)
    } catch (_: DateTimeParseException) {
        null
    }
}
