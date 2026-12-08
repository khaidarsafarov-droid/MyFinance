package com.truckerload.domain.maintenance

/**
 * Amber "due soon" band. A reminder is soon when it is not yet due and either
 * 1,500 miles or 7 days remain, whichever applies to its type.
 */
object MaintenanceDue {
    const val SOON_MILES = 1_500L
    const val SOON_DAYS = 7L

    fun milesSoon(isDue: Boolean, remainingMiles: Long, intervalMiles: Long): Boolean {
        if (isDue || intervalMiles <= 0L) return false
        return remainingMiles in 1..SOON_MILES
    }

    fun dateSoon(isDue: Boolean, daysLeft: Long?): Boolean {
        if (isDue || daysLeft == null) return false
        return daysLeft in 1..SOON_DAYS
    }
}
