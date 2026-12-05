package com.truckerload.domain.share

import com.truckerload.domain.ingest.ReceiptKind
import com.truckerload.domain.ingest.ReceiptKindClassifier
import com.truckerload.domain.model.ScanDocumentCategory
import com.truckerload.domain.model.ScanDocumentFinder
import com.truckerload.domain.parser.DieselTextParser
import com.truckerload.domain.parser.PaycheckTextParser
import com.truckerload.domain.parser.RateConfirmationLoadParser
import com.truckerload.sync.telegram.MaintenanceReceiptHint
import java.util.Locale

/**
 * Picker rows in the same order as the iOS share sheet.
 * DEF has no column on [com.truckerload.domain.model.Diesel]; the row still exists and
 * uses the diesel form with the same "DEF" location prefix the Telegram importer writes.
 */
enum class ShareImportType {
    LOAD,
    DIESEL,
    DEF,
    PAYCHECK,
    RATE_CONFIRMATION,
    EXPENSES,
    MAINTENANCE,
    TRUCK,
    OTHER,
}

/** File shape after the sender's MIME and the display name are read together. */
enum class SharedFileFormat {
    XLSX,
    XLS,
    CSV,
    PDF,
    IMAGE,
    TEXT,
    OTHER,
}

/**
 * Where a chosen type is handed off. Spreadsheet diesel and a fuel receipt use different screens.
 * Load and rate confirmation both use the existing add-load document import.
 */
enum class ShareImportDestination {
    ADD_LOAD,
    DIESEL_SPREADSHEET,
    DIESEL_RECEIPT,
    DIESEL_DEF,
    ADD_PAYCHECK,
    MISC_EXPENSES,
    MAINTENANCE,
    GALLERY_TRUCK,
    GALLERY_OTHER,
}

/**
 * Picker order, which formats each journal can take, and the screen that already imports them.
 * Formats come from the importers, not from the share-sheet MIME list.
 */
object ShareImportCatalog {

    val pickerOrder: List<ShareImportType> = listOf(
        ShareImportType.LOAD,
        ShareImportType.DIESEL,
        ShareImportType.DEF,
        ShareImportType.PAYCHECK,
        ShareImportType.RATE_CONFIRMATION,
        ShareImportType.EXPENSES,
        ShareImportType.MAINTENANCE,
        ShareImportType.TRUCK,
        ShareImportType.OTHER,
    )

    fun accepts(type: ShareImportType, format: SharedFileFormat): Boolean = format in formats(type)

    private fun formats(type: ShareImportType): Set<SharedFileFormat> = when (type) {
        ShareImportType.LOAD,
        ShareImportType.PAYCHECK,
        -> documentFormats

        ShareImportType.DIESEL -> documentFormats

        ShareImportType.DEF -> receiptFormats

        ShareImportType.RATE_CONFIRMATION -> rateFormats

        ShareImportType.EXPENSES,
        ShareImportType.MAINTENANCE,
        -> photoFormats

        ShareImportType.TRUCK,
        ShareImportType.OTHER,
        -> galleryFormats
    }

    fun destination(type: ShareImportType, format: SharedFileFormat): ShareImportDestination? {
        if (!accepts(type, format)) return null
        return when (type) {
            ShareImportType.LOAD,
            ShareImportType.RATE_CONFIRMATION,
            -> ShareImportDestination.ADD_LOAD

            ShareImportType.DIESEL -> dieselDestination(format)

            ShareImportType.DEF -> ShareImportDestination.DIESEL_DEF

            ShareImportType.PAYCHECK -> ShareImportDestination.ADD_PAYCHECK

            ShareImportType.EXPENSES -> ShareImportDestination.MISC_EXPENSES

            ShareImportType.MAINTENANCE -> ShareImportDestination.MAINTENANCE

            ShareImportType.TRUCK -> ShareImportDestination.GALLERY_TRUCK

            ShareImportType.OTHER -> ShareImportDestination.GALLERY_OTHER
        }
    }

    private fun dieselDestination(format: SharedFileFormat): ShareImportDestination = when (format) {
        SharedFileFormat.XLSX -> ShareImportDestination.DIESEL_SPREADSHEET
        else -> ShareImportDestination.DIESEL_RECEIPT
    }

    /** Deep-link token. Does not reuse tokens that already open a different screen. */
    fun routeToken(destination: ShareImportDestination): String = when (destination) {
        ShareImportDestination.ADD_LOAD -> "add_load"

        ShareImportDestination.DIESEL_SPREADSHEET -> ROUTE_DIESEL_SHEET

        ShareImportDestination.DIESEL_RECEIPT,
        ShareImportDestination.DIESEL_DEF,
        -> "add_diesel"

        ShareImportDestination.ADD_PAYCHECK -> "add_paycheck"

        ShareImportDestination.MISC_EXPENSES -> ROUTE_EXPENSES

        ShareImportDestination.MAINTENANCE -> ROUTE_MAINTENANCE

        ShareImportDestination.GALLERY_TRUCK,
        ShareImportDestination.GALLERY_OTHER,
        -> ROUTE_GALLERY
    }

    const val ROUTE_DIESEL_SHEET = "share_diesel_sheet"
    const val ROUTE_EXPENSES = "share_expenses"
    const val ROUTE_MAINTENANCE = "share_maintenance"
    const val ROUTE_GALLERY = "gallery/scans"

    private val documentFormats = setOf(
        SharedFileFormat.XLSX,
        SharedFileFormat.CSV,
        SharedFileFormat.PDF,
        SharedFileFormat.IMAGE,
        SharedFileFormat.TEXT,
    )
    private val rateFormats = setOf(
        SharedFileFormat.PDF,
        SharedFileFormat.IMAGE,
        SharedFileFormat.TEXT,
    )
    private val photoFormats = setOf(SharedFileFormat.IMAGE)
    private val receiptFormats = setOf(
        SharedFileFormat.CSV,
        SharedFileFormat.PDF,
        SharedFileFormat.IMAGE,
        SharedFileFormat.TEXT,
    )
    private val galleryFormats = setOf(SharedFileFormat.PDF, SharedFileFormat.IMAGE)
}

/**
 * `application/octet-stream` is only a spreadsheet, CSV, or PDF when the name says so.
 * PDF is included because rate confirmations and settlements are already imported.
 */
object ShareOctetNames {

    const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    const val MIME_XLS = "application/vnd.ms-excel"
    const val MIME_CSV = "text/csv"
    const val MIME_CSV_ALT = "text/comma-separated-values"
    const val MIME_PDF = "application/pdf"
    const val MIME_OCTET = "application/octet-stream"

    val acceptedExtensions: Set<String> = setOf("xlsx", "xls", "csv", "pdf")

    fun extension(displayName: String?, uri: String?): String? {
        val fromName = leaf(displayName)
        val fromUri = leaf(uri?.substringBefore('?'))
        return listOf(fromName, fromUri).firstNotNullOfOrNull { name ->
            val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
            val dotted = ".$ext"
            ext.takeIf { it.isNotEmpty() && it.length <= MAX_EXT_LEN && dotted != name.lowercase(Locale.US) }
        }
    }

    fun allows(displayName: String?, uri: String?): Boolean = extension(displayName, uri) in acceptedExtensions

    fun mimeForExtension(displayName: String?, uri: String?): String? = when (extension(displayName, uri)) {
        "xlsx" -> MIME_XLSX
        "xls" -> MIME_XLS
        "csv" -> MIME_CSV
        "pdf" -> MIME_PDF
        else -> null
    }

    private const val MAX_EXT_LEN = 5

    private fun leaf(raw: String?): String {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return ""
        return value.substringAfterLast('/').substringAfterLast('\\')
    }
}

/** MIME + display name + magic bytes, without trusting the sender's type alone. */
object ShareFileFormats {

    fun detect(mime: String?, displayName: String?, uri: String?, header: ByteArray = ByteArray(0)): SharedFileFormat {
        val type = mime?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        val ext = ShareOctetNames.extension(displayName, uri)
        return asPdf(type, ext, header)
            ?: asImage(type, ext, header)
            ?: asXlsx(type, ext, header)
            ?: asXls(type, ext, header)
            ?: asCsv(type, ext)
            ?: asText(type, ext)
            ?: SharedFileFormat.OTHER
    }

    private fun asPdf(type: String, ext: String?, header: ByteArray): SharedFileFormat? {
        val named = type == ShareOctetNames.MIME_PDF || ext == "pdf"
        return if (named || isPdf(header)) SharedFileFormat.PDF else null
    }

    private fun asImage(type: String, ext: String?, header: ByteArray): SharedFileFormat? {
        val named = type.startsWith("image/") || ext in IMAGE_EXT
        return if (named || isJpeg(header) || isPng(header)) SharedFileFormat.IMAGE else null
    }

    private fun asXlsx(type: String, ext: String?, header: ByteArray): SharedFileFormat? {
        val named = ext == "xlsx" || type == ShareOctetNames.MIME_XLSX
        val zippedExcel = isZip(header) && (excelMime(type) || excelExt(ext))
        return if (named || zippedExcel) SharedFileFormat.XLSX else null
    }

    private fun asXls(type: String, ext: String?, header: ByteArray): SharedFileFormat? {
        val classic = ext == "xls" || type == ShareOctetNames.MIME_XLS
        return if (classic && !isZip(header)) SharedFileFormat.XLS else null
    }

    private fun asCsv(type: String, ext: String?): SharedFileFormat? = when {
        ext == "csv" || csvMime(type) -> SharedFileFormat.CSV
        else -> null
    }

    private fun asText(type: String, ext: String?): SharedFileFormat? =
        if (type == "text/plain" || ext == "txt") SharedFileFormat.TEXT else null

    private fun excelMime(type: String): Boolean = type == ShareOctetNames.MIME_XLS || type == ShareOctetNames.MIME_XLSX

    private fun excelExt(ext: String?): Boolean = ext == "xls" || ext == "xlsx"

    private fun csvMime(type: String): Boolean =
        type == ShareOctetNames.MIME_CSV || type == ShareOctetNames.MIME_CSV_ALT || type == "application/csv"

    private fun isZip(header: ByteArray): Boolean = startsWith(header, ZIP_MAGIC)

    private fun isPdf(header: ByteArray): Boolean = startsWith(header, PDF_MAGIC)

    private fun isJpeg(header: ByteArray): Boolean = startsWith(header, JPEG_MAGIC)

    private fun isPng(header: ByteArray): Boolean = startsWith(header, PNG_MAGIC)

    private fun startsWith(header: ByteArray, magic: ByteArray): Boolean {
        if (header.size < magic.size) return false
        return header.copyOfRange(0, magic.size).contentEquals(magic)
    }

    private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "heif")

    @Suppress("MagicNumber")
    private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B)

    private val PDF_MAGIC = "%PDF-".toByteArray(Charsets.US_ASCII)

    @Suppress("MagicNumber")
    private val JPEG_MAGIC = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())

    @Suppress("MagicNumber")
    private val PNG_MAGIC = byteArrayOf(0x89.toByte(), 0x50)
}

/**
 * Which picker row to highlight. A null result means nothing is preselected.
 * A load that [ShareLoadClassifier] already accepts never reaches this: that share is saved directly.
 */
object ShareTypeDetection {

    fun preselect(text: String, name: String?, format: SharedFileFormat, sheet: Boolean = false): ShareImportType? {
        val detected = guess(text, name, sheet)
        return detected?.takeIf { ShareImportCatalog.accepts(it, format) }
    }

    private fun guess(text: String, fileName: String?, dieselSheetParsed: Boolean): ShareImportType? = when {
        dieselSheetParsed -> ShareImportType.DIESEL
        MaintenanceReceiptHint.matches(text, fileName) -> ShareImportType.MAINTENANCE
        else -> fromKind(text, fileName) ?: fromLooksLike(text, fileName) ?: truckGuess(text, fileName)
    }

    private fun fromKind(text: String, fileName: String?): ShareImportType? = when (kindOf(text, fileName)) {
        ReceiptKind.DEF -> ShareImportType.DEF
        ReceiptKind.DIESEL -> ShareImportType.DIESEL
        ReceiptKind.PAYCHECK -> ShareImportType.PAYCHECK
        ReceiptKind.LOAD -> loadOrRate(text, fileName)
        ReceiptKind.UNKNOWN -> null
    }

    private fun truckGuess(text: String, fileName: String?): ShareImportType? {
        val inferred = ScanDocumentFinder.infer(null, fileName.orEmpty(), text)
        return if (inferred == ScanDocumentCategory.TRUCK) ShareImportType.TRUCK else null
    }

    private fun kindOf(text: String, fileName: String?): ReceiptKind = ReceiptKindClassifier.classify(text, fileName)

    private fun loadOrRate(text: String, fileName: String?): ShareImportType {
        val rate = RateConfirmationLoadParser.looksLike(text, fileName)
        return if (rate) ShareImportType.RATE_CONFIRMATION else ShareImportType.LOAD
    }

    private fun fromLooksLike(text: String, fileName: String?): ShareImportType? = when {
        RateConfirmationLoadParser.looksLike(text, fileName) -> ShareImportType.RATE_CONFIRMATION
        PaycheckTextParser.looksLikePaycheck(text, fileName) -> ShareImportType.PAYCHECK
        DieselTextParser.looksLikeDiesel(text) -> ShareImportType.DIESEL
        else -> null
    }
}
