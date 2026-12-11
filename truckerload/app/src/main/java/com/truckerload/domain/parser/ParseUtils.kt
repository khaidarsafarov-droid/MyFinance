@file:Suppress("ktlint", "MaxLineLength")

package com.truckerload.domain.parser

import java.util.Calendar
import java.util.Locale

internal object ParseUtils {

    fun parseMoney(raw: String?): Double {
        if (raw.isNullOrBlank()) return 0.0
        return DecimalInput.parse(raw) ?: 0.0
    }

    fun parseMiles(raw: String?): Double {
        if (raw.isNullOrBlank()) return 0.0
        return DecimalInput.parse(raw.replace("mi", "", ignoreCase = true)) ?: 0.0
    }

    /**
     * Fixes Relay typos where the decimal was dropped from Total Loaded Miles
     * (e.g. `182781` instead of `1827.81`), which otherwise tanks fleet RPM to ~$1.
     *
     * Only rewrites clearly absurd values: miles ≥ 10_000 and rate/miles < $0.50,
     * and only when dividing by 10/100/1000 yields a plausible RPM band.
     */
    fun sanitizeLoadedMiles(miles: Double, totalRate: com.truckerload.domain.money.Money): Double {
        if (miles < ABSURD_MILES_THRESHOLD || totalRate.cents <= 0L) return miles
        val rpmCents = totalRate.cents / miles
        if (rpmCents >= MIN_PLAUSIBLE_RPM_CENTS) return miles
        for (divisor in MILES_DECIMAL_FIX_DIVISORS) {
            val fixed = miles / divisor
            if (fixed < MIN_FIXED_MILES || fixed > MAX_FIXED_MILES) continue
            val fixedRpmCents = totalRate.cents / fixed
            if (fixedRpmCents in MIN_FIXED_RPM_CENTS..MAX_FIXED_RPM_CENTS) {
                return (Math.round(fixed * 100.0) / 100.0)
            }
        }
        return miles
    }

    private const val ABSURD_MILES_THRESHOLD = 10_000.0
    private const val MIN_PLAUSIBLE_RPM_CENTS = 50.0
    private const val MIN_FIXED_RPM_CENTS = 80.0
    private const val MAX_FIXED_RPM_CENTS = 600.0
    private const val MIN_FIXED_MILES = 50.0
    private const val MAX_FIXED_MILES = 5_000.0
    private val MILES_DECIMAL_FIX_DIVISORS = doubleArrayOf(100.0, 10.0, 1000.0)

    /** d/m/y with a real year (`26` or `2026`): `24/7/365` or a phone fragment is not a date. */
    private val slashDate = Regex("""(?<![\d/.-])(\d{1,2})[./-](\d{1,2})[./-](\d{4}|\d{2})(?![\d/.-])""")

    /**
     * True when [doc] writes dates day-first: at least one unambiguous `25/03/2026` and no
     * unambiguous month-first `03/25/2026`. Then `04/03/2026` in the same document is 4 March.
     */
    fun detectDayFirst(doc: String): Boolean {
        val pairs = slashDate.findAll(doc).mapNotNull { m ->
            val a = m.groupValues[1].toIntOrNull()
            val b = m.groupValues[2].toIntOrNull()
            if (a == null || b == null) null else a to b
        }.toList()
        val monthFirst = pairs.any { (a, b) -> b > 12 && a in 1..12 }
        return !monthFirst && pairs.any { (a, b) -> a > 12 && b in 1..12 }
    }

    fun normalizeDate(
        raw: String?,
        defaultYear: Int = Calendar.getInstance().get(Calendar.YEAR),
        referenceMillis: Long? = null,
        preferDayFirst: Boolean = false,
    ): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim()
        val iso = Regex("""(?<!\d)(\d{4})-(\d{2})-(\d{2})(?!\d)""")
        iso.findAll(trimmed).forEach {
            val year = it.groupValues[1].toIntOrNull() ?: return@forEach
            val month = it.groupValues[2].toIntOrNull() ?: return@forEach
            val day = it.groupValues[3].toIntOrNull() ?: return@forEach
            return CalendarDates.isoOrNull(year, month, day) ?: return@forEach
        }

        // Dotted numeric dates. Both parts ≤ 12 stay day/month. A month above 12 is a US date
        // whose slashes were read as dots (07.21.2026 → 21 July).
        val dotted = Regex("""(?<!\d)(\d{1,2})\.(\d{1,2})\.(\d{4})(?!\d)""")
        dotted.findAll(trimmed).forEach {
            val a = it.groupValues[1].toIntOrNull() ?: return@forEach
            val b = it.groupValues[2].toIntOrNull() ?: return@forEach
            val year = it.groupValues[3].toIntOrNull() ?: return@forEach
            val (month, day) = when {
                b > 12 && a in 1..12 -> a to b
                else -> b to a
            }
            CalendarDates.isoOrNull(year, month, day)?.let { isoDate -> return isoDate }
        }

        // Same separator twice. A 3-digit "year" (24/7/365) and mixed ./- are not dates.
        val dashed = Regex("""(?<!\d)(\d{1,2})([./-])(\d{1,2})\2(\d{2}|\d{4})(?!\d)""")
        dashed.findAll(trimmed).forEach {
            val a = it.groupValues[1].toIntOrNull() ?: return@forEach
            val separator = it.groupValues[2]
            val b = it.groupValues[3].toIntOrNull() ?: return@forEach
            val yearRaw = it.groupValues[4]
            val year = when (yearRaw.length) {
                4 -> yearRaw.toIntOrNull() ?: return@forEach
                2 -> 2000 + (yearRaw.toIntOrNull() ?: return@forEach)
                else -> return@forEach
            }
            val (month, day) = when {
                a > 12 && b in 1..12 -> b to a
                b > 12 && a in 1..12 -> a to b
                separator == "." -> b to a
                preferDayFirst -> b to a
                else -> a to b
            }
            CalendarDates.isoOrNull(year, month, day)?.let { isoDate -> return isoDate }
        }

        val us = Regex("""(?<![\d/])(\d{1,2})/(\d{1,2})(?:/(\d{2}|\d{4}))?(?![\d/])""")
        us.findAll(trimmed).forEach {
            val first = it.groupValues[1].toIntOrNull() ?: return@forEach
            val second = it.groupValues[2].toIntOrNull() ?: return@forEach
            if (first !in 1..31 || second !in 1..31) return@forEach
            if (it.value == "24/7") return@forEach
            val (monthNum, dayNum) = when {
                first > 12 && second in 1..12 -> second to first
                second > 12 && first in 1..12 -> first to second
                preferDayFirst -> second to first
                else -> first to second
            }
            if (monthNum !in 1..12 || dayNum !in 1..31) return@forEach
            val ref = referenceMillis?.takeIf { it > 0L }
                ?: Calendar.getInstance().apply {
                    set(Calendar.YEAR, defaultYear)
                    set(Calendar.MONTH, Calendar.JUNE)
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 12)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            val year = when {
                it.groupValues[3].length == 4 -> it.groupValues[3].toIntOrNull() ?: defaultYear
                it.groupValues[3].length == 2 -> 2000 + (it.groupValues[3].toIntOrNull() ?: (defaultYear % 100))
                referenceMillis != null && referenceMillis > 0L ->
                    com.truckerload.utils.LoadDateRepair.resolveRelayYear(monthNum, dayNum, ref)
                else -> com.truckerload.utils.LoadDateRepair.resolveRelayYear(
                    month = monthNum,
                    day = dayNum,
                    anchorYear = defaultYear,
                    referenceMillis = ref,
                )
            }
            CalendarDates.isoOrNull(year, monthNum, dayNum)?.let { isoDate -> return isoDate }
            // A yearless Feb 29 belongs to the nearest leap year, as in the text-month parser.
            if (it.groupValues[3].isEmpty() && monthNum == FEBRUARY && dayNum == LEAP_DAY) {
                val anchor = java.time.Instant.ofEpochMilli(ref).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                CalendarDates.resolveYear(FEBRUARY, LEAP_DAY, anchor, maxFutureDays = LEAP_SEARCH_DAYS)?.let { leap -> return leap.toString() }
            }
        }

        normalizeTextMonthDate(trimmed, defaultYear, referenceMillis).takeIf { it.isNotBlank() }?.let { return it }
        return ""
    }

    /**
     * Parses `Jul 15, 2026` / `July 15 2026` / `15 Jul 2026`. A 2-digit "year" that is really
     * the hour of a time (`Nov 27, 10:45 AM`) is not a year. With [referenceMillis] a yearless
     * `Nov 27` / `27 Nov` resolves to the closest year to that instant.
     */
    fun normalizeTextMonthDate(
        raw: String?,
        defaultYear: Int = Calendar.getInstance().get(Calendar.YEAR),
        referenceMillis: Long? = null,
    ): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim()
        val monthMap = mapOf(
            "jan" to 1, "january" to 1,
            "feb" to 2, "february" to 2,
            "mar" to 3, "march" to 3,
            "apr" to 4, "april" to 4,
            "may" to 5,
            "jun" to 6, "june" to 6,
            "jul" to 7, "july" to 7,
            "aug" to 8, "august" to 8,
            "sep" to 9, "sept" to 9, "september" to 9,
            "oct" to 10, "october" to 10,
            "nov" to 11, "november" to 11,
            "dec" to 12, "december" to 12,
        )

        val mdY = Regex(
            """(?i)\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\.?\s+(\d{1,2})(?:st|nd|rd|th)?(?:,)?\s+(\d{4}|\d{2})(?![\d:])(?!\s*[ap]\.?m\b)""",
        ).find(trimmed)
        if (mdY != null) {
            val month = monthMap[mdY.groupValues[1].lowercase(Locale.US)] ?: return ""
            val day = mdY.groupValues[2].toIntOrNull() ?: return ""
            val yearRaw = mdY.groupValues[3]
            val year = if (yearRaw.length == 2) 2000 + yearRaw.toInt() else yearRaw.toInt()
            return CalendarDates.isoOrNull(year, month, day) ?: ""
        }

        val dMY = Regex(
            """(?i)\b(\d{1,2})(?:st|nd|rd|th)?\s+(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\.?\s+(\d{4}|\d{2})(?![\d:])(?!\s*[ap]\.?m\b)""",
        ).find(trimmed)
        if (dMY != null) {
            val day = dMY.groupValues[1].toIntOrNull() ?: return ""
            val month = monthMap[dMY.groupValues[2].lowercase(Locale.US)] ?: return ""
            val yearRaw = dMY.groupValues[3]
            val year = if (yearRaw.length == 2) 2000 + yearRaw.toInt() else yearRaw.toInt()
            return CalendarDates.isoOrNull(year, month, day) ?: ""
        }
        val ref = referenceMillis?.takeIf { it > 0L } ?: return ""
        return YearlessTextDate.resolve(trimmed, monthMap, ref)
    }

    /** Delegates to trucking week-year helpers in WeekUtils. */
    fun weekAndYearFromDate(dateStr: String): Pair<Int, Int> =
        com.truckerload.utils.getWeekNumberAndYearFromDate(dateStr.takeIf { it.length >= 10 })

    data class AddressParts(
        val facilityCode: String?,
        val fullAddress: String,
        val city: String,
        val state: String,
        val zip: String
    )

    fun parseAddressLine(raw: String): AddressParts {
        val line = raw.trim().trimEnd(',', ';')
        if (line.isBlank()) {
            return AddressParts(null, "", "", "", "")
        }

        val slashParts = line.split("/").map { it.trim() }.filter { it.isNotBlank() }
        if (slashParts.size >= 2) {
            val facility = slashParts.first().takeIf { it.length <= 24 }
            val street = slashParts.getOrNull(1).orEmpty()
            val cityStateZip = slashParts.drop(2).joinToString(", ").ifBlank { slashParts.last() }
            val (city, state, zip) = parseCityStateZip(cityStateZip)
            val full = listOfNotNull(facility, street, cityStateZip).joinToString(", ")
            return AddressParts(facility, full, city, state, zip)
        }

        // "Toronto, ON M5H 2N2, CA" is Canada. The trailing CA is the country, not California.
        if (CITY_PROVINCE_POSTAL.matches(line)) {
            val (city, state, zip) = parseCityStateZip(line)
            return AddressParts(null, line, city, state, zip)
        }

        // Relay one-liner: "SWF2, Garner, NC" / "TOL3, Perrysburg, OH 43551"
        parseFacilityCityState(line)?.let { return it }

        val (city, state, zip) = parseCityStateZip(line)
        return AddressParts(null, line, city, state, zip)
    }

    /**
     * `FACILITY, City, ST[ ZIP]` where facility is a Relay warehouse code (no spaces).
     * Requires at least two commas so plain `City, ST` stays a city/state pair.
     */
    private fun parseFacilityCityState(line: String): AddressParts? {
        val m = Regex(
            """^([A-Za-z0-9][A-Za-z0-9\-]{0,23}),\s*(.+),\s*([A-Za-z]{2}|[A-Za-z][A-Za-z .]+[A-Za-z])\s*(\d{5}(?:-\d{4})?)?\s*$""",
        ).find(line) ?: return null
        val facility = m.groupValues[1].trim()
        val city = m.groupValues[2].trim()
        val stateRaw = m.groupValues[3].trim()
        val state = normalizeUsState(stateRaw)
        val zip = m.groupValues.getOrNull(4).orEmpty()
        if (city.isBlank() || state.isBlank()) return null
        // Reject accidental "City, County, ST" where first token looks like a multi-word city fragment.
        if (facility.contains(' ')) return null
        val looksLikeState = state.length == 2 || US_STATE_NAMES.containsKey(stateRaw.lowercase(Locale.US))
        if (!looksLikeState) return null
        return AddressParts(
            facilityCode = facility,
            fullAddress = line,
            city = city,
            state = state,
            zip = zip,
        )
    }

    /**
     * `City, ON M5H 2N2`, also `ON, M5H 2N2`, `L6T-5M3`, `M5H2N2` and a trailing `, Canada` / `, CA`.
     */
    private val CITY_PROVINCE_POSTAL = Regex(
        """^(.+),\s*((?i:AB|BC|MB|NB|NL|NS|NT|NU|ON|PE|QC|SK|YT))(?:,\s*|\s+)([A-Za-z]\d[A-Za-z])[\s\-–—]*(\d[A-Za-z]\d)(?:(?:,\s*|\s+)(?i:Canada|CAN|CA))?\s*$""",
    )

    private fun parseCityStateZip(part: String): Triple<String, String, String> {
        val trimmed = part.trim()
        if (trimmed.isBlank()) return Triple("", "", "")

        // Prefer trailing 2-letter state so "SWF2, Garner, NC" does not treat Garner as state.
        Regex("""^(.+),\s*([A-Za-z]{2})\s+(\d{5}(?:-\d{4})?)\s*$""").find(trimmed)?.let { m ->
            return Triple(
                cityFromLeft(m.groupValues[1]),
                m.groupValues[2].uppercase(Locale.US),
                m.groupValues[3],
            )
        }
        CITY_PROVINCE_POSTAL.find(trimmed)?.let { m ->
            val postal = (m.groupValues[3] + " " + m.groupValues[4]).uppercase(Locale.US)
            return Triple(
                cityFromLeft(m.groupValues[1]),
                m.groupValues[2].uppercase(Locale.US),
                postal,
            )
        }
        Regex("""^(.+),\s*([A-Za-z]{2})\s*$""").find(trimmed)?.let { m ->
            return Triple(
                cityFromLeft(m.groupValues[1]),
                m.groupValues[2].uppercase(Locale.US),
                "",
            )
        }
        // Full state name: "PERRYSBURG, Ohio 43551"
        Regex("""^(.+),\s*([A-Za-z][A-Za-z .]+[A-Za-z])\s*(\d{5}(?:-\d{4})?)?\s*$""").find(trimmed)?.let { m ->
            val stateRaw = m.groupValues[2].trim()
            val state = normalizeUsState(stateRaw)
            if (state.length == 2 || US_STATE_NAMES.containsKey(stateRaw.lowercase(Locale.US))) {
                return Triple(
                    cityFromLeft(m.groupValues[1]),
                    state,
                    m.groupValues.getOrNull(3).orEmpty(),
                )
            }
        }
        return Triple(trimmed, "", "")
    }

    private fun cityFromLeft(left: String): String {
        val trimmed = left.trim()
        return trimmed.substringAfterLast(',').trim().ifBlank { trimmed }
    }

    /** Parses multi-line Relay address block (facility, street, city/state/zip). */
    fun parseMultiLineAddress(lines: List<String>): AddressParts {
        val cleaned = lines.map { it.trim() }.filter { it.isNotBlank() }
        if (cleaned.isEmpty()) {
            return AddressParts(null, "", "", "", "")
        }
        // One-liner Relay labels: "SWF2, Garner, NC"
        if (cleaned.size == 1) return parseAddressLine(cleaned[0])

        val cityStateIndex = cleaned.indexOfLast { line ->
            val parsed = parseCityStateZip(line)
            parsed.second.isNotBlank() || parsed.third.isNotBlank()
        }
        val (city, state, zip) = if (cityStateIndex >= 0) {
            parseCityStateZip(cleaned[cityStateIndex])
        } else {
            Triple("", "", "")
        }

        val facility = if (cityStateIndex > 0) cleaned.first() else cleaned.firstOrNull()
        val streetLines = when {
            cityStateIndex > 1 -> cleaned.subList(1, cityStateIndex)
            cityStateIndex == 1 -> emptyList()
            cleaned.size > 1 -> cleaned.drop(1)
            else -> emptyList()
        }
        val street = streetLines.joinToString(", ")
        val full = listOfNotNull(facility, street.takeIf { it.isNotBlank() }, cleaned.getOrNull(cityStateIndex))
            .filter { it.isNotBlank() }
            .joinToString(", ")

        return AddressParts(
            facilityCode = facility?.takeIf { it.length <= 24 && !it.contains(',') && cityStateIndex > 0 },
            fullAddress = full.ifBlank { cleaned.joinToString(", ") },
            city = city,
            state = state,
            zip = zip,
        )
    }

    fun normalizeUsState(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.length == 2) return trimmed.uppercase(Locale.US)
        return US_STATE_NAMES[trimmed.lowercase(Locale.US)] ?: trimmed.uppercase(Locale.US)
    }

    private val US_STATE_NAMES = mapOf(
        "alabama" to "AL", "alaska" to "AK", "arizona" to "AZ", "arkansas" to "AR",
        "california" to "CA", "colorado" to "CO", "connecticut" to "CT", "delaware" to "DE",
        "florida" to "FL", "georgia" to "GA", "hawaii" to "HI", "idaho" to "ID",
        "illinois" to "IL", "indiana" to "IN", "iowa" to "IA", "kansas" to "KS",
        "kentucky" to "KY", "louisiana" to "LA", "maine" to "ME", "maryland" to "MD",
        "massachusetts" to "MA", "michigan" to "MI", "minnesota" to "MN", "mississippi" to "MS",
        "missouri" to "MO", "montana" to "MT", "nebraska" to "NE", "nevada" to "NV",
        "new hampshire" to "NH", "new jersey" to "NJ", "new mexico" to "NM", "new york" to "NY",
        "north carolina" to "NC", "north dakota" to "ND", "ohio" to "OH", "oklahoma" to "OK",
        "oregon" to "OR", "pennsylvania" to "PA", "rhode island" to "RI", "south carolina" to "SC",
        "south dakota" to "SD", "tennessee" to "TN", "texas" to "TX", "utah" to "UT",
        "vermont" to "VT", "virginia" to "VA", "washington" to "WA", "west virginia" to "WV",
        "wisconsin" to "WI", "wyoming" to "WY", "district of columbia" to "DC",
    )

    fun firstMatch(text: String, patterns: List<Regex>): String? {
        for (pattern in patterns) {
            val value = pattern.find(text)?.groupValues?.getOrNull(1)?.trim()
            if (!value.isNullOrBlank()) return value
        }
        return null
    }

    private const val FEBRUARY = 2
    private const val LEAP_DAY = 29
    private const val LEAP_SEARCH_DAYS = 400L
}
