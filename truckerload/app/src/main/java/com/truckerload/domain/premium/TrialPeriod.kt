package com.truckerload.domain.premium

/** Unit of a Play ISO-8601 billing period. */
enum class TrialPeriodUnit { DAYS, WEEKS, MONTHS, YEARS }

/** A Play billing period such as "P14D", "P1W", "P1M" or "P1Y", for copy. */
data class TrialPeriod(val count: Int, val unit: TrialPeriodUnit) {
    companion object {
        private val SINGLE = Regex("""^P(\d+)([DWMY])$""")

        /** Null for blank or compound periods Play does not use for trials (e.g. "P1M2D"). */
        fun parse(iso: String?): TrialPeriod? {
            val match = SINGLE.matchEntire(iso?.trim()?.uppercase().orEmpty())
            val count = match?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }
            val unit = when (match?.groupValues?.get(2)) {
                "D" -> TrialPeriodUnit.DAYS
                "W" -> TrialPeriodUnit.WEEKS
                "M" -> TrialPeriodUnit.MONTHS
                "Y" -> TrialPeriodUnit.YEARS
                else -> null
            }
            return if (count != null && unit != null) TrialPeriod(count, unit) else null
        }
    }
}
