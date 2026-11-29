package com.truckerload.utils

import com.truckerload.data.local.DeletedLoadLookupImpl
import com.truckerload.data.repository.LoadRepository
import com.truckerload.data.repository.RoomLoadStore
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.StopType
import com.truckerload.domain.parser.LoadImportHelper
import com.truckerload.domain.parser.LoadProcessor
import com.truckerload.domain.parser.ParseUtils
import com.truckerload.domain.parser.ParserConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import com.truckerload.domain.parser.DecimalInput
import com.truckerload.domain.units.MeasurementUnits

object LoadImporter {

    @Suppress("MaxLineLength")
    private val linePattern = Regex(
        """^\s*(?:\d+\.\s*)?(\d{2}\.\d{2}\.\d{4})\s*\|\s*(.+?)\s*(?:→|->)\s*(.+?)\s*\|\s*([\d.,]+)\s*(mi|miles|km|kilometers?|км)\s*\|\s*\$?\s*([\d.,]+)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    @Suppress("MaxLineLength")
    data class ImportResult(val imported: Int, val skipped: Int, val parsed: Int, val updated: Int = 0, val replaced: Int = 0)

    @Suppress("MaxLineLength")
    data class ParsedLoadRow(val date: String, val pointA: String, val pointB: String, val totalMiles: Double, val totalRate: Double)

    fun parseExportText(text: String): List<ParsedLoadRow> = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .mapNotNull { line -> parseLine(line) }
        .toList()

    fun toLoads(rows: List<ParsedLoadRow>, rawSource: String = ""): List<Load> {
        val now = System.currentTimeMillis()
        return rows.map { row ->
            val isoDate = toIsoDate(row.date)
            val tripId = buildTripId(isoDate, row.pointA, row.pointB)
            val load = Load(
                id = tripId,
                tripId = tripId,
                date = isoDate,
                totalRate = com.truckerload.domain.money.Money.fromDollars(row.totalRate),
                totalMiles = row.totalMiles,
                pointA = row.pointA.trim(),
                pointB = row.pointB.trim(),
                puCount = 1,
                delCount = 1,
                weekNumber = 0,
                year = 0,
                rawMessage = rawSource,
                parsedAt = now,
                updatedAt = now,
                stops = listOf(
                    run {
                        // FIX: FACILITY, City, ST via ParseUtils — not first-comma split
                        val addr = ParseUtils.parseAddressLine(row.pointA)
                        Stop(
                            id = 0,
                            loadId = tripId,
                            stopNumber = 1,
                            type = StopType.PU,
                            puNumber = null,
                            note = null,
                            scheduledTime = "",
                            timezone = "",
                            facilityCode = addr.facilityCode,
                            fullAddress = addr.fullAddress.ifBlank { row.pointA.trim() },
                            city = addr.city,
                            state = addr.state,
                            zip = addr.zip,
                        )
                    },
                    run {
                        val addr = ParseUtils.parseAddressLine(row.pointB)
                        Stop(
                            id = 0,
                            loadId = tripId,
                            stopNumber = 2,
                            type = StopType.DEL,
                            puNumber = null,
                            note = null,
                            scheduledTime = "",
                            timezone = "",
                            facilityCode = addr.facilityCode,
                            fullAddress = addr.fullAddress.ifBlank { row.pointB.trim() },
                            city = addr.city,
                            state = addr.state,
                            zip = addr.zip,
                        )
                    },
                ),
                penalties = emptyList(),
            )
            val (weekNumber, year) = getLoadReportingWeek(load)
            load.copy(weekNumber = weekNumber, year = year)
        }
    }

    fun duplicateKey(load: Load): String = load.tripId.uppercase(Locale.US)

    @Suppress("MaxLineLength")
    suspend fun importFromText(loadRepository: LoadRepository, text: String, config: ParserConfig = ParserConfig()): ImportResult =
        withContext(Dispatchers.IO) {
            val rows = parseExportText(text)
            if (rows.isEmpty()) return@withContext ImportResult(0, 0, 0)
            val loads = toLoads(rows, text.take(500))
            val processor = LoadProcessor(RoomLoadStore(loadRepository), DeletedLoadLookupImpl.fromOpenDatabase())
            val stats = LoadImportHelper.processAll(
                processor = processor,
                loads = loads,
                config = config,
                playFeedback = true,
            )
            ImportResult(
                imported = stats.changed,
                skipped = stats.skipped,
                parsed = rows.size,
                updated = stats.updated,
                replaced = stats.replaced,
            )
        }

    private fun parseLine(line: String): ParsedLoadRow? {
        if (line.startsWith("=") || line.startsWith("🚛") || line.startsWith("📦") ||
            line.startsWith("📊") || line.startsWith("📝") ||
            line.startsWith("Дата экспорта") || line.startsWith("Export date") ||
            line.startsWith("Всего рейсов") || line.startsWith("Total loads") ||
            line.startsWith("Общий доход") || line.startsWith("Total income") ||
            line.startsWith("Общие мили") || line.startsWith("Total miles") ||
            line.startsWith("Средний") || line.startsWith("Средняя") ||
            line.startsWith("Avg income") || line.startsWith("Avg rate")
        ) {
            return null
        }
        val match = linePattern.matchEntire(line.replace("->", "→")) ?: return null
        val date = match.groupValues[1]
        val pointA = match.groupValues[2].trim()
        val pointB = match.groupValues[3].trim()
        val distance = parseNumber(match.groupValues[DISTANCE_GROUP])
        val unit = match.groupValues[UNIT_GROUP].lowercase(Locale.US)
        val miles = if (unit == "km" || unit == "км" || unit.startsWith("kilometer")) {
            MeasurementUnits.storedDistance(distance, metric = true)
        } else {
            distance
        }
        val rate = parseNumber(match.groupValues[RATE_GROUP])
        if (pointA.isBlank() || pointB.isBlank() || miles <= 0 || rate <= 0) return null
        return ParsedLoadRow(date, pointA, pointB, miles, rate)
    }

    private const val DISTANCE_GROUP = 4
    private const val UNIT_GROUP = 5
    private const val RATE_GROUP = 6

    private fun parseNumber(raw: String): Double = DecimalInput.parse(raw) ?: 0.0

    private fun toIsoDate(displayDate: String): String {
        val parts = displayDate.split(".")
        if (parts.size != 3) return displayDate
        return "${parts[2]}-${parts[1]}-${parts[0]}"
    }

    private fun buildTripId(isoDate: String, pointA: String, pointB: String): String {
        val hash = "$isoDate|$pointA|$pointB"
            .uppercase(Locale.US)
            .hashCode()
            .toUInt()
            .toString(16)
            .uppercase(Locale.US)
        return "EXP-$hash"
    }
}
