@file:Suppress("ktlint")

package com.truckerload.domain.import.parser

import com.truckerload.domain.money.Money
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.StopType
import com.truckerload.domain.model.withRouteMetrics
import com.truckerload.domain.parser.ParseUtils
import com.truckerload.utils.getLoadReportingWeek
import java.util.Locale

/** Minimal CSV: TripId,Rate,Miles,Origin,Destination,Date,... */
class CsvLoadParser : LoadParser {
    override fun parse(input: String): List<Load> {
        val text = input.removePrefix("\uFEFF")
        val delimiter = delimiterOf(text)
        // A tab export can start with an empty column, so tabs are not trimmed off a TSV row.
        val lines = text.lineSequence()
            .map { line -> if (delimiter == '\t') line.trim { it == ' ' || it == '\r' } else line.trim() }
            .filter { it.isNotBlank() }
            .toList()
        if (lines.size < 2) return emptyList()

        // FIX: quote-aware split so "SWF2, Garner, NC" stays one column
        val headers = splitCsvLine(lines.first(), delimiter).map { it.trim().trim('\uFEFF').lowercase(Locale.US) }
        val tripIdx = indexOfHeader(headers, "trip", "tripid")
        val rateIdx = indexOfHeader(headers, "rate")
        val milesIdx = indexOfHeader(headers, "mile", "miles", "mileage")
        val originIdx = indexOfHeader(headers, "origin", "from").let { idx ->
            if (idx != -1) idx
            else headers.indexOfFirst {
                headerHasToken(it, setOf("pickup")) && !headerHasToken(it, setOf("date"))
            }
        }
        val destIdx = indexOfHeader(headers, "dest", "destination", "to").let { idx ->
            if (idx != -1) idx
            else headers.indexOfFirst {
                headerHasToken(it, setOf("delivery")) && !headerHasToken(it, setOf("date"))
            }
        }
        val dateIdx = headers.indexOfFirst {
            it == "date" ||
                it.contains("pickup_date") ||
                it == "pickup date" ||
                (it.contains("pu") && it.contains("date"))
        }

        if (tripIdx == -1 || rateIdx == -1) return emptyList()

        val now = System.currentTimeMillis()
        return lines.drop(1).mapNotNull { line ->
            val cols = splitCsvLine(line, delimiter)
            if (cols.size <= maxOf(tripIdx, rateIdx)) return@mapNotNull null

            val tripId = cols[tripIdx].uppercase(Locale.US)
            val rate = Money.fromDollars(ParseUtils.parseMoney(cols[rateIdx]))
            if (!rate.isPositive()) return@mapNotNull null
            val rawMiles = milesIdx.takeIf { it != -1 && it < cols.size }
                ?.let { ParseUtils.parseMiles(cols[it]) } ?: 0.0
            // FIX: apply Relay typo sanitization (same as LoadMessageParser / Room mapper)
            val miles = ParseUtils.sanitizeLoadedMiles(rawMiles, rate)
            val pointA = originIdx.takeIf { it != -1 && it < cols.size }?.let { cols[it] }.orEmpty()
            val pointB = destIdx.takeIf { it != -1 && it < cols.size }?.let { cols[it] }.orEmpty()
            val dateRaw = dateIdx.takeIf { it != -1 && it < cols.size }?.let { cols[it] }.orEmpty()
            val date = ParseUtils.normalizeDate(dateRaw).takeIf { it.length >= 10 }.orEmpty()
            // FIX: reject undated rows instead of silently assigning the current week
            if (date.isBlank()) return@mapNotNull null

            if (tripId.isBlank() || !rate.isPositive()) return@mapNotNull null

            val originAddr = ParseUtils.parseAddressLine(pointA)
            val destAddr = ParseUtils.parseAddressLine(pointB)

            val stops = buildList {
                if (pointA.isNotBlank()) {
                    add(
                        Stop(
                            id = 0, loadId = tripId, stopNumber = 1, type = StopType.PU,
                            puNumber = null, note = null, scheduledTime = "", timezone = "",
                            // FIX: FACILITY, City, ST via ParseUtils — not first-comma split
                            facilityCode = originAddr.facilityCode,
                            fullAddress = originAddr.fullAddress.ifBlank { pointA },
                            city = originAddr.city,
                            state = originAddr.state,
                            zip = originAddr.zip,
                        )
                    )
                }
                if (pointB.isNotBlank()) {
                    add(
                        Stop(
                            id = 0, loadId = tripId, stopNumber = 2, type = StopType.DEL,
                            puNumber = null, note = null, scheduledTime = "", timezone = "",
                            facilityCode = destAddr.facilityCode,
                            fullAddress = destAddr.fullAddress.ifBlank { pointB },
                            city = destAddr.city,
                            state = destAddr.state,
                            zip = destAddr.zip,
                        )
                    )
                }
            }

            val draft = Load(
                id = tripId,
                tripId = tripId,
                date = date,
                totalRate = rate,
                totalMiles = miles,
                pointA = pointA,
                pointB = pointB,
                puCount = stops.count { it.type == StopType.PU },
                delCount = stops.count { it.type == StopType.DEL },
                weekNumber = 0,
                year = 0,
                rawMessage = line,
                parsedAt = now,
                updatedAt = now,
                stops = stops,
            )
            val (week, year) = getLoadReportingWeek(draft)
            draft.copy(weekNumber = week, year = year).withRouteMetrics()
        }
    }

    companion object {
        fun indexOfHeader(headers: List<String>, vararg tokens: String): Int =
            headers.indexOfFirst { headerHasToken(it, tokens.toSet()) }

        fun headerHasToken(header: String, tokens: Set<String>): Boolean {
            val parts = header.lowercase(Locale.US)
                .split(Regex("[^a-z0-9]+"))
                .filter { it.isNotEmpty() }
            if (parts.any { it in tokens }) return true
            val compact = parts.joinToString("")
            return tokens.any { it.replace(" ", "") == compact }
        }

        /**
         * RFC 4180-ish field split: commas inside `"..."` do not delimit columns;
         * `""` inside quotes is an escaped quote.
         */
        /**
         * The delimiter used most often outside quotes on the first non-blank line.
         * A tie or no delimiter stays a comma.
         */
        fun delimiterOf(text: String): Char {
            val head = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim('\uFEFF').orEmpty()
            val counts = mutableMapOf(',' to 0, ';' to 0, '\t' to 0)
            var inQuotes = false
            for (c in head) {
                if (c == '"') inQuotes = !inQuotes
                if (!inQuotes && c in counts) counts[c] = counts.getValue(c) + 1
            }
            val best = counts.maxByOrNull { it.value } ?: return ','
            return if (best.value == 0 || best.value == counts.getValue(',')) ',' else best.key
        }

        fun splitCsvLine(line: String, delimiter: Char = ','): List<String> {
            val result = ArrayList<String>()
            val current = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < line.length) {
                val c = line[i]
                when {
                    c == '"' -> {
                        if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                            current.append('"')
                            i++
                        } else {
                            inQuotes = !inQuotes
                        }
                    }
                    c == delimiter && !inQuotes -> {
                        result.add(current.toString().trim())
                        current.setLength(0)
                    }
                    else -> current.append(c)
                }
                i++
            }
            result.add(current.toString().trim())
            return result
        }
    }
}
