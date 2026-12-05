package com.truckerload.domain.share

import java.util.Locale

/**
 * File types the share sheet and the import picker can tell apart.
 * Spreadsheet bytes still go through [com.truckerload.domain.importing.DieselSpreadsheetParser].
 */
object FuelFileTypes {

    const val XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    const val XLS = "application/vnd.ms-excel"
    const val CSV = "text/csv"
    const val CSV_ALT = "text/comma-separated-values"
    const val OCTET = "application/octet-stream"
    const val PDF = "application/pdf"
    const val TEXT = "text/plain"
    const val DOC = "application/msword"
    const val DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

    val SPREADSHEET_MIMES = setOf(XLSX, XLS, CSV, CSV_ALT)
    private val spreadsheetExt = setOf("xlsx", "xls", "csv")
    private val imageExt = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif")

    fun mime(raw: String?): String =
        raw?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()

    fun extension(name: String?): String? {
        val base = name?.substringAfterLast('/')?.substringAfterLast('\\')?.trim().orEmpty()
        val ext = base.substringAfterLast('.', missingDelimiterValue = "")
        if (ext.isEmpty() || ext.equals(base, ignoreCase = true)) return null
        return ext.lowercase(Locale.US)
    }

    fun isSpreadsheetMime(raw: String?): Boolean = mime(raw) in SPREADSHEET_MIMES

    fun isOctet(raw: String?): Boolean = mime(raw) == OCTET

    /**
     * `application/octet-stream` is a fuel file only when the display name or the URI
     * path ends in .xlsx, .xls, or .csv.
     */
    fun octetSpreadsheet(displayName: String?, uri: String?): Boolean {
        val fromName = extension(displayName)
        val fromUri = extension(uri)
        return fromName in spreadsheetExt || fromUri in spreadsheetExt
    }

    /** Prefer a name that still shows .xlsx, .xls, or .csv so later routing can see it. */
    fun spreadsheetLabel(displayName: String?, uri: String?): String {
        val uriName = uri?.substringAfterLast('/')?.substringAfterLast('\\')
        val named = displayName?.takeIf { extension(it) in spreadsheetExt }
        val fromUri = uriName?.takeIf { extension(it) in spreadsheetExt }
        return named ?: fromUri ?: displayName?.takeIf { it.isNotBlank() } ?: uriName.orEmpty()
    }

    fun isSpreadsheet(rawMime: String?, fileName: String?): Boolean {
        val type = mime(rawMime)
        val named = extension(fileName) in spreadsheetExt
        return type in SPREADSHEET_MIMES || ((type == OCTET || type.isEmpty()) && named)
    }

    fun isImage(rawMime: String?, fileName: String?): Boolean {
        val type = mime(rawMime)
        if (type.startsWith("image/")) return true
        val named = extension(fileName) in imageExt
        return named && (type.isEmpty() || type == OCTET)
    }

    fun isPdf(rawMime: String?, fileName: String?): Boolean {
        if (mime(rawMime) == PDF) return true
        val named = extension(fileName) == "pdf"
        return named && (mime(rawMime).isEmpty() || isOctet(rawMime))
    }

    fun isPlainText(rawMime: String?, fileName: String?): Boolean {
        if (mime(rawMime) == TEXT) return true
        val named = extension(fileName) == "txt"
        return named && (mime(rawMime).isEmpty() || isOctet(rawMime))
    }

    /** Rate confirmations are read as text after PDF extraction or OCR, not as workbooks. */
    fun isRateConfirmation(rawMime: String?, fileName: String?): Boolean =
        isPdf(rawMime, fileName) || isImage(rawMime, fileName) || isPlainText(rawMime, fileName)

    /** Same extensions [com.truckerload.domain.paycheck.PaycheckSourceFileNames] already stores. */
    fun isPaycheck(rawMime: String?, fileName: String?): Boolean {
        val type = mime(rawMime)
        val word = type == DOC || type == DOCX || extension(fileName) in setOf("doc", "docx")
        return isPdf(rawMime, fileName) || isImage(rawMime, fileName) || isPlainText(rawMime, fileName) || word
    }

    /**
     * Add load already opens any file and lets the document extractor
     * read PDF, photos, text, and office documents.
     */
    fun isLoadDocument(rawMime: String?, fileName: String?): Boolean {
        val office = extension(fileName) in setOf("csv", "json", "html", "htm", "xml", "log", "docx", "xlsx")
        return isRateConfirmation(rawMime, fileName) ||
            isSpreadsheet(rawMime, fileName) ||
            isPaycheck(rawMime, fileName) ||
            office
    }
}
