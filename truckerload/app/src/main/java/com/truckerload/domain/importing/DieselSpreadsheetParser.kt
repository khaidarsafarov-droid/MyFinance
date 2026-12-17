@file:Suppress("ktlint")

package com.truckerload.domain.importing

import com.truckerload.domain.week.WeekStartRuntime
import com.truckerload.utils.getWeekNumberAndYearFromDate
import com.truckerload.utils.getWeekRange
import java.time.LocalDate
import java.util.Locale
import com.truckerload.domain.parser.DecimalInput
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.domain.units.MeasurementUnits

/**
 * Parses fleet diesel exports such as
 * `Khaidar-Safarov_2026-08-17-2026-08-23.xlsx` (driver + Sun–Sat date range + transaction rows).
 */
object DieselSpreadsheetParser {

    private val FILE_NAME =
        Regex("""(?i)^(.+?)_(\d{4}-\d{2}-\d{2})-(\d{4}-\d{2}-\d{2})(?:\.xlsx)+$""")
    private val ISO_DATE = Regex("""(?<!\d)(\d{4})[./-](\d{1,2})[./-](\d{1,2})(?!\d)""")
    private val US_DATE = Regex("""(?<!\d)(\d{1,2})[./-](\d{1,2})[./-](\d{2,4})(?!\d)""")

    /** Excel 1900 date system: serial 1 is 1900-01-01, so day 0 is 1899-12-30. */
    private val EXCEL_EPOCH: LocalDate = LocalDate.of(1899, 12, 30)
    private const val MIN_EXCEL_SERIAL = 20_000.0
    private const val MAX_EXCEL_SERIAL = 80_000.0

    private val DATE_HEADERS = setOf(
        "date", "transaction date", "trans date", "trx date", "post date", "purchase date",
        "дата",
    )
    private val GALLONS_EXACT = setOf(
        "gallons", "qty", "quantity", "volume", "галлоны", "гал",
    )
    private val LITERS_HEADERS = setOf(
        "liters", "litres", "liter", "litre", "литры", "литр", "л",
        "fuel liters", "volume l", "volume (l)", "qty (l)",
    )
    private val GALLONS_HEADERS = GALLONS_EXACT + LITERS_HEADERS + setOf(
        "fuel qty", "product qty", "total qty",
    )
    private val LIST_PRICE_HEADERS = setOf(
        "ppg", "price per gallon", "unit price", "price/gal", "avg ppg", "price / gal",
        "цена / гал", "цена за галлон",
        "price per liter", "price per litre", "price/l", "price / l", "цена / л", "цена за литр",
    )
    private val DISCOUNT_PRICE_HEADERS = setOf(
        "disc ppu", "discount ppu", "disc ppg", "discount ppg", "discount price", "disc price",
    )
    private val AMOUNT_EXACT = setOf(
        "amt", "amount", "net amount", "total amount", "fuel cost", "сумма",
    )
    private val AMOUNT_LOOSE = setOf("gross", "spend", "итого", "total")
    private val LOCATION_HEADERS = setOf(
        "location", "merchant", "site", "station", "merchant name", "stop",
        "место", "локация", "маршрут",
    )
    private val CITY_HEADERS = setOf("city", "город")
    private val STATE_HEADERS = setOf("state", "state/prov", "province", "штат")
    private val PRODUCT_HEADERS = setOf(
        "product", "fuel type", "fuel", "product description", "type", "item",
    )
    private val DRIVER_HEADERS = setOf("driver", "driver name", "driver's name", "водитель")

    private const val HEADER_SEARCH_ROWS = 20
    private const val MIN_HEADER_SCORE = 2

    fun parse(bytes: ByteArray, fileName: String): DieselSpreadsheetImport {
        val table = readTable(bytes, fileName)
        require(table.isNotEmpty()) { "empty_workbook" }
        val meta = parseFileName(fileName)
        val headerIdx = findHeaderRowIndex(table)
            ?: error("header_not_found")
        val columns = mapColumns(table[headerIdx])
        var driverFromSheet: String? = null
        val fills = table.drop(headerIdx + 1).mapNotNull { row ->
            if (driverFromSheet == null) {
                driverFromSheet = columns.driver?.let { cellAt(row, it) }
            }
            parseDataRow(row, columns)
        }
        require(fills.isNotEmpty()) { "no_fuel_rows" }
        val anchorDate = meta?.second
            ?: fills.mapNotNull { it.transactionDate }.minOrNull()
            ?: error("week_unknown")
        val (weekNumber, year) = getWeekNumberAndYearFromDate(anchorDate, WeekStartRuntime.diesel)
        val (canonicalStart, canonicalEnd, _) = getWeekRange(weekNumber, year, WeekStartRuntime.diesel)
        return DieselSpreadsheetImport(
            fileName = fileName,
            driverName = meta?.first ?: driverFromSheet,
            weekStartDate = canonicalStart,
            weekEndDate = canonicalEnd,
            weekNumber = weekNumber,
            year = year,
            fills = fills,
        )
    }

    /**
     * .xlsx is a ZIP workbook. CSV is parsed as text. Classic BIFF .xls is refused —
     * the picker does not offer that MIME, and a shared .xls must not look like an empty sheet.
     */
    private fun readTable(bytes: ByteArray, fileName: String): List<List<String>> = when {
        isZip(bytes) -> XlsxWorkbookReader.readPrimaryTable(bytes)
        isClassicExcel(bytes, fileName) -> error("xls_unsupported")
        else -> DieselCsvTable.read(bytes)
    }

    @Suppress("MagicNumber")
    private fun isZip(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()

    private fun isClassicExcel(bytes: ByteArray, fileName: String): Boolean {
        if (isOleCompound(bytes)) return true
        val base = fileName.substringAfterLast('/').substringAfterLast('\\').lowercase(Locale.US)
        return base.endsWith(".xls") && !base.endsWith(".xlsx")
    }

    @Suppress("MagicNumber")
    private fun isOleCompound(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        val marker = bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte()
        val rest = bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()
        return marker && rest
    }

    /** How many fuel columns the best header row of [rows] recognises (0 when there is no header row). */
    internal fun headerQuality(rows: List<List<String>>): Int =
        rows.take(HEADER_SEARCH_ROWS).maxOfOrNull { headerScore(it) }?.takeIf { it >= MIN_HEADER_SCORE } ?: 0

    internal fun findHeaderRowIndex(rows: List<List<String>>): Int? {
        val limit = minOf(rows.size, HEADER_SEARCH_ROWS)
        var bestIdx: Int? = null
        var bestScore = 0
        for (i in 0 until limit) {
            val score = headerScore(rows[i])
            if (score > bestScore) {
                bestScore = score
                bestIdx = i
            }
        }
        return bestIdx?.takeIf { bestScore >= MIN_HEADER_SCORE }
    }

    private fun headerScore(row: List<String>): Int {
        val normalized = row.map { normalizeHeader(it) }
        var score = 0
        if (pick(normalized, DATE_HEADERS) != null) score++
        if (pickGallons(normalized) != null) score++
        if (pickAmount(normalized) != null) score++
        if (pick(normalized, LOCATION_HEADERS) != null || pick(normalized, CITY_HEADERS) != null) score++
        if (pickListPrice(normalized) != null || pick(normalized, DISCOUNT_PRICE_HEADERS) != null) score++
        return score
    }

    private data class ColumnMap(
        val date: Int? = null,
        val gallons: Int? = null,
        val listPrice: Int? = null,
        val discountPrice: Int? = null,
        val amount: Int? = null,
        val location: Int? = null,
        val city: Int? = null,
        val state: Int? = null,
        val product: Int? = null,
        val driver: Int? = null,
        val volumeMetric: Boolean = false,
        val priceMetric: Boolean = false,
    )

    private fun mapColumns(header: List<String>): ColumnMap {
        val normalized = header.map { normalizeHeader(it) }
        val gallons = pickGallons(normalized)
        val listPrice = pickListPrice(normalized)
        val volumeMetric = volumeLooksMetric(gallons?.let { normalized[it] })
        val date = pick(normalized, DATE_HEADERS)
        val discountPrice = pick(normalized, DISCOUNT_PRICE_HEADERS)
        val amount = pickAmount(normalized)
        val location = pick(normalized, LOCATION_HEADERS)
        val city = pick(normalized, CITY_HEADERS)
        val state = pick(normalized, STATE_HEADERS)
        val driver = pick(normalized, DRIVER_HEADERS)
        val claimed = setOfNotNull(date, gallons, listPrice, discountPrice, amount, location, city, state, driver)
        return ColumnMap(
            date = date,
            gallons = gallons,
            listPrice = listPrice,
            discountPrice = discountPrice,
            amount = amount,
            location = location,
            city = city,
            state = state,
            product = pickProduct(normalized, claimed),
            driver = driver,
            volumeMetric = volumeMetric,
            priceMetric = priceLooksMetric(listPrice?.let { normalized[it] }, volumeMetric),
        )
    }

    /**
     * Exact paid-amount headers (`Amt`, `Amount`) beat sheet totals such as
     * "Total Payables" and discount columns such as "Disc Amt".
     */
    private fun pickAmount(normalized: List<String>): Int? {
        val exact = normalized.indexOfFirst { it in AMOUNT_EXACT }
        if (exact >= 0) return exact
        return normalized.indexOfFirst { cell ->
            headerHit(cell, AMOUNT_LOOSE) && !isRollupAmount(cell)
        }.takeIf { it >= 0 }
    }

    private fun isRollupAmount(cell: String): Boolean =
        cell.contains("disc") || cell.contains("payable") || cell.contains("fee") ||
            cell.contains("qty") || cell.contains("adjustment") || cell.contains("discount")

    private fun pickGallons(normalized: List<String>): Int? {
        val exact = normalized.indexOfFirst { it in GALLONS_EXACT }
        if (exact >= 0) return exact
        return pick(normalized, GALLONS_HEADERS)
    }

    /** Rack / list price. Discount columns stay on [pick] of [DISCOUNT_PRICE_HEADERS]. */
    private fun pickListPrice(normalized: List<String>): Int? =
        normalized.indexOfFirst { cell ->
            headerHit(cell, LIST_PRICE_HEADERS) && !cell.contains("disc")
        }.takeIf { it >= 0 }

    /**
     * Product is the fuel name. "Fuel Qty" and "Fuel Cost" contain the word fuel, but they are
     * the volume and the amount. An exact product header wins over a looser one.
     */
    private fun pickProduct(normalized: List<String>, claimed: Set<Int>): Int? {
        val exact = normalized.indices.firstOrNull { index ->
            val cell = normalized[index]
            index !in claimed && cell in PRODUCT_HEADERS && !isQuantityOrMoneyHeader(cell)
        }
        if (exact != null) return exact
        // "Fuel Card", "Fuel Date" or "Fuel Discount" hold a card number, a day or money, not the fuel name.
        return normalized.indices.firstOrNull { index ->
            val cell = normalized[index]
            index !in claimed && headerHit(cell, PRODUCT_HEADERS) &&
                !isQuantityOrMoneyHeader(cell) && !isNonProductHeader(cell)
        }
    }

    private fun isNonProductHeader(cell: String): Boolean =
        cell.split(Regex("[^\\p{L}0-9#]+")).any { it in NON_PRODUCT_WORDS }

    private val NON_PRODUCT_WORDS = setOf(
        "card", "date", "stop", "station", "site", "location", "merchant", "city", "state", "discount", "disc",
        "adjustment", "adj", "tax", "taxes", "surcharge", "fsc", "rebate", "fee", "fees", "advance", "deduction",
        "quantity", "volume", "gallons", "gal", "liters", "litres", "number", "no", "id", "#", "driver", "unit",
        "truck", "total", "payment", "paid", "account",
    )

    private fun isQuantityOrMoneyHeader(cell: String): Boolean =
        headerHit(cell, GALLONS_HEADERS) ||
            headerHit(cell, LIST_PRICE_HEADERS) ||
            headerHit(cell, DISCOUNT_PRICE_HEADERS) ||
            cell in AMOUNT_EXACT ||
            headerHit(cell, AMOUNT_LOOSE) ||
            cell.contains("qty") ||
            cell.contains("price") ||
            cell.contains("cost") ||
            cell.contains("amount")

    private fun pick(normalized: List<String>, candidates: Set<String>): Int? =
        normalized.indexOfFirst { cell -> headerHit(cell, candidates) }.takeIf { it >= 0 }

    private fun headerHit(cell: String, candidates: Set<String>): Boolean {
        if (cell.isBlank()) return false
        if (cell in candidates) return true
        val words = cell.split(' ', '/', '-')
        return candidates.any { candidate ->
            if (candidate.length <= 3) words.any { it == candidate } else cell.contains(candidate)
        }
    }

    private fun parseDataRow(row: List<String>, columns: ColumnMap): ParsedDieselFill? {
        val rawLine = row.filter { it.isNotBlank() }.joinToString(" | ")
        if (rawLine.isBlank()) return null

        val product = columns.product?.let { row.getOrNull(it) }?.trim()?.takeIf { it.isNotBlank() }
        if (product != null && !isDieselProduct(product)) return null

        // A station named "Total" is a real fill. Skip only a missing date, or a date cell
        // that is itself a totals label ("Total", "Итого") rather than a calendar day.
        val dateCell = columns.date?.let { row.getOrNull(it) }
        if (isTotalsLabel(dateCell)) return null
        // iOS parity (#147): a sheet WITH a date column drops a row whose date is blank; a sheet
        // with no date column keeps its rows and the import falls back to the chosen week.
        val date = if (columns.date == null) null else parseDateCell(dateCell) ?: return null
        if (date == null && isUndatedFooter(rawLine)) return null
        val location = joinLocation(
            name = columns.location?.let { cellAt(row, it) },
            city = columns.city?.let { cellAt(row, it) },
            state = columns.state?.let { cellAt(row, it) },
        )
        val rawVolume = columns.gallons?.let { parseNumber(row.getOrNull(it)) }
        val gallons = rawVolume?.let { volume ->
            if (columns.volumeMetric) MeasurementUnits.storedVolume(volume, metric = true) else volume
        }
        val rawList = columns.listPrice?.let { parseNumber(row.getOrNull(it)) }
        val listPrice = rawList?.let { price ->
            if (columns.priceMetric) MeasurementUnits.storedPricePerVolume(price, metric = true) else price
        }
        val rawDiscount = columns.discountPrice?.let { parseNumber(row.getOrNull(it)) }
        val discountPrice = rawDiscount?.let { price ->
            if (columns.priceMetric) MeasurementUnits.storedPricePerVolume(price, metric = true) else price
        }
        val paidPrice = discountPrice ?: listPrice
        var amount = columns.amount?.let { parseNumber(row.getOrNull(it)) }
        if (amount == null && gallons != null && paidPrice != null) {
            amount = gallons * paidPrice
        }
        if (amount == null || amount <= 0.0) return null
        val week = date?.let { getWeekNumberAndYearFromDate(it, WeekStartRuntime.diesel) }
        if (week != null && (week.first <= 0 || week.second <= 0)) return null
        return ParsedDieselFill(
            transactionDate = date,
            location = location,
            gallons = gallons,
            pricePerGallon = listPrice,
            discountPricePerGallon = discountPrice,
            totalAmount = amount,
            productLabel = product,
            rawLine = rawLine,
            weekNumber = week?.first,
            year = week?.second,
        )
    }

    /** With no date to tell rows apart, a line that says Total / Итого is the sheet footer. */
    private fun isUndatedFooter(rawLine: String): Boolean {
        val lower = rawLine.lowercase(Locale.US)
        return lower.contains("total") || lower.startsWith("итого")
    }

    /** The date cell is a footer label, not a station name in another column. */
    private fun isTotalsLabel(value: String?): Boolean {
        val cell = value?.trim()?.lowercase(Locale.US)?.replace(Regex("\\s+"), " ").orEmpty()
        val exact = cell == "total" || cell == "totals" || cell == "итого"
        val prefix = cell.startsWith("grand total") || cell.startsWith("total payables")
        return cell.isNotEmpty() && (exact || prefix)
    }

    internal fun joinLocation(name: String?, city: String?, state: String?): String? {
        val parts = mutableListOf<String>()
        fun add(value: String?) {
            val trimmed = value?.trim()?.takeIf { it.isNotBlank() } ?: return
            if (parts.any { it.equals(trimmed, ignoreCase = true) }) return
            parts += trimmed
        }
        add(name)
        add(city)
        add(state)
        return parts.joinToString(", ").takeIf { it.isNotBlank() }
    }

    private fun cellAt(row: List<String>, index: Int): String? =
        row.getOrNull(index)?.trim()?.takeIf { it.isNotBlank() }

    private fun volumeLooksMetric(header: String?): Boolean = when {
        header.isNullOrBlank() -> DisplayUnits.isMetric
        headerHit(header, LITERS_HEADERS) || "liter" in header || "литр" in header -> true
        "gal" in header || "гал" in header -> false
        else -> DisplayUnits.isMetric
    }

    private fun priceLooksMetric(header: String?, volumeMetric: Boolean): Boolean = when {
        header.isNullOrBlank() -> volumeMetric
        "liter" in header || "litre" in header || "литр" in header -> true
        header.endsWith("/l") || header.endsWith("/ л") || " / l" in header -> true
        "gal" in header || "ppg" in header || "гал" in header -> false
        else -> volumeMetric
    }

    private fun isDieselProduct(label: String): Boolean {
        val lower = label.lowercase(Locale.US)
        if (lower.contains("def") || lower.contains("reefer") || lower.contains("unleaded") ||
            lower.contains("gasoline") || lower.contains("cash advance")
        ) {
            return false
        }
        return lower.contains("diesel") || lower.contains("d2") || lower.contains("ulsd") ||
            lower.contains("fuel") || lower.isBlank()
    }

    internal fun parseFileName(fileName: String): Triple<String, String, String>? {
        val base = fileName.substringAfterLast('/').substringAfterLast('\\')
        val match = FILE_NAME.matchEntire(base) ?: return null
        val driver = match.groupValues[1].replace('-', ' ').trim()
        return Triple(driver, match.groupValues[2], match.groupValues[3])
    }

    internal fun normalizeHeader(value: String): String =
        value.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")

    internal fun parseDateCell(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        ISO_DATE.find(trimmed)?.let {
            return String.format(Locale.US, "%04d-%02d-%02d", it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3].toInt())
        }
        US_DATE.find(trimmed)?.let {
            var year = it.groupValues[3].toInt()
            if (year < 100) year += 2000
            val a = it.groupValues[1].toInt()
            val b = it.groupValues[2].toInt()
            val (month, day) = if (a > 12) b to a else a to b
            return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
        }
        return parseExcelSerial(trimmed)
    }

    /** Whole days of an Excel serial. Time-of-day fraction is ignored. */
    internal fun parseExcelSerial(raw: String): String? {
        val serial = raw.toDoubleOrNull() ?: return null
        if (serial < MIN_EXCEL_SERIAL || serial > MAX_EXCEL_SERIAL) return null
        return EXCEL_EPOCH.plusDays(serial.toLong()).toString()
    }

    internal fun parseNumber(raw: String?): Double? = DecimalInput.parse(raw)
}
