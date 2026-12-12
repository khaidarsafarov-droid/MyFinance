package com.truckerload.domain.parser

import com.truckerload.domain.model.Load
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * The real pickup day of a load (`loads.pickupDate`). A rate con or BOL brought in as a document
 * keeps the pickup date printed in its first stop. Pickup alarms use it and fall back to the load
 * date only when it is empty. Same rule as iOS `LoadPickupDate`.
 */
object LoadPickupDate {
    private const val ISO_DAY_LENGTH = 10

    /** The first stop's pickup date in [text], or null when the document has none. */
    fun fromDocument(text: String, referenceMillis: Long, today: LocalDate): String? =
        valid(PickupDateFinder.find(text, referenceMillis, today))

    /** The day pickup alarms start from: the stored pickup date, else the load date. */
    fun alarmDay(load: Load): String = valid(load.pickupDate) ?: load.date

    /** `yyyy-MM-dd` when [raw] starts with a real calendar day, else null. */
    fun valid(raw: String?): String? {
        val day = raw?.trim()?.take(ISO_DAY_LENGTH) ?: return null
        if (day.length != ISO_DAY_LENGTH) return null
        return try {
            LocalDate.parse(day).toString()
        } catch (_: DateTimeParseException) {
            null
        }
    }
}
