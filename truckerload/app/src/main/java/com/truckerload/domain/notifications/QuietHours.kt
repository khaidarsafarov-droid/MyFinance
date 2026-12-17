package com.truckerload.domain.notifications

/**
 * Quiet hours, always handled as minutes from midnight (0..1439), so 22:30 is 1350 and 00:15 is 15.
 *
 * Older builds stored clock hours (0..23) under the legacy keys; [fromLegacyStorage] converts those once
 * when they are read. Current values live under separate minute keys, so 00:00–00:23 is never mistaken
 * for a whole hour.
 */
object QuietHours {
    const val MINUTES_PER_HOUR = 60
    const val MINUTES_IN_DAY = 24 * MINUTES_PER_HOUR
    const val DEFAULT_START_HOUR = 22
    const val DEFAULT_END_HOUR = 7
    const val DEFAULT_START_MINUTES = DEFAULT_START_HOUR * MINUTES_PER_HOUR
    const val DEFAULT_END_MINUTES = DEFAULT_END_HOUR * MINUTES_PER_HOUR

    /** Legacy storage and old backups: 0..23 were clock hours, 24..1439 minutes. */
    fun fromLegacyStorage(stored: Int): Int = when {
        stored in 0..23 -> stored * MINUTES_PER_HOUR
        else -> normalize(stored)
    }

    /**
     * Backup restore: the exact minute key when the file has it (so 00:01–00:23 stays minutes),
     * otherwise the legacy value through [fromLegacyStorage]. Null when the file has neither.
     */
    fun fromBackup(exactMinutes: Int?, legacyValue: Int?): Int? {
        if (exactMinutes != null) return normalize(exactMinutes)
        return legacyValue?.let(::fromLegacyStorage)
    }

    fun normalize(minutes: Int): Int = minutes.coerceIn(0, MINUTES_IN_DAY - 1)

    /** All three arguments are minutes from midnight; no hour heuristic is applied. */
    fun isActive(nowMinutes: Int, startMinutes: Int, endMinutes: Int, enabled: Boolean): Boolean {
        if (!enabled) return false
        val now = normalize(nowMinutes)
        val start = normalize(startMinutes)
        val end = normalize(endMinutes)
        return when {
            start == end -> true
            start < end -> now in start until end
            else -> now >= start || now < end
        }
    }

    fun label(minutes: Int): String {
        val m = normalize(minutes)
        return String.format(
            java.util.Locale.US,
            "%02d:%02d",
            m / MINUTES_PER_HOUR,
            m % MINUTES_PER_HOUR,
        )
    }
}
