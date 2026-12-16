package com.truckerload.utils

import android.content.Context
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.withRouteMetrics
import com.truckerload.domain.parser.ParseUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.Locale

/**
 * Exports loads to UTF-8 CSV for Excel / Google Sheets. Same 10 columns, order, number format,
 * BOM and dated file name as iOS (GB-137 area 5 #13), so a CPA gets one layout from either phone.
 */
object CsvExporter {

    private const val EXPORTS_SUBDIR = "exports"

    /** UTF-8 byte order mark: Excel on Windows then reads the arrow and Cyrillic correctly. */
    const val BOM = "\uFEFF"

    const val CSV_HEADER = "trip_id,date,point_a,point_b,total_rate,total_miles,rpm,stops,week,year"

    /** Pure row formatter for unit tests and export. Miles are driven miles (loaded + deadhead), always in miles. */
    fun formatLoadCsvRow(load: Load): String {
        val metrics = load.withRouteMetrics()
        val rate = metrics.totalRate.cents / 100.0
        // FIX: sanitize typo miles so export RPM matches Room-mapped journal values
        val miles = ParseUtils.sanitizeLoadedMiles(metrics.totalMiles, metrics.totalRate) +
            metrics.deadheadMiles.coerceAtLeast(0.0)
        // A cancelled load's TONU over deadhead is not a lane rate.
        val rpm = if (miles > 0 && !metrics.isCancelled) rate / miles else 0.0
        val stops = metrics.stops.size.takeIf { it > 0 } ?: (metrics.puCount + metrics.delCount)
        return listOf(
            escape(metrics.tripId),
            escape(metrics.date),
            escape(metrics.pointA),
            escape(metrics.pointB),
            money(rate),
            money(miles),
            money(rpm),
            stops.toString(),
            metrics.weekNumber.toString(),
            metrics.year.toString(),
        ).joinToString(",")
    }

    /** Whole file text: BOM, header, one row per load, newest first, "\n" line ends. */
    fun csvText(loads: List<Load>): String {
        val sorted = loads.sortedByDescending { it.date.ifBlank { "0000-00-00" } }
        return BOM + (listOf(CSV_HEADER) + sorted.map(::formatLoadCsvRow)).joinToString("\n") + "\n"
    }

    /** "TruckoRig-loads-2026-12-16.csv", like iOS. */
    fun fileName(today: LocalDate): String = BrandConstants.FILE_PREFIX + "-loads-" + today + ".csv"

    suspend fun exportAllLoads(context: Context, loads: List<Load>): File = withContext(Dispatchers.IO) {
        require(loads.isNotEmpty()) { "no loads" }
        val dir = File(context.getExternalFilesDir(null), EXPORTS_SUBDIR).apply { mkdirs() }
        File(dir, fileName(LocalDate.now())).apply { writeText(csvText(loads), Charsets.UTF_8) }
    }

    private fun money(value: Double): String = String.format(Locale.US, "%.2f", value)

    private fun escape(value: String): String {
        if (!value.contains(',') && !value.contains('"') && !value.contains('\n')) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }
}
