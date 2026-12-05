package com.truckerload.domain.share

/**
 * Import destinations the app already has a screen for.
 * Order is the picker order.
 */
enum class SharedImportKind {
    LOAD,
    RATE_CONFIRMATION,
    DIESEL,
    PAYCHECK,
    MAINTENANCE,
    EXPENSE,
}

/**
 * Where a chosen kind hands the file. Routes match [com.truckerload.presentation.navigation.Routes].
 * Blank route means the file does not fit that section.
 */
enum class ImportDestination(val route: String) {
    ADD_LOAD_DOCUMENT("add_load"),
    DIESEL_SPREADSHEET("diesel"),
    DIESEL_RECEIPT("add_diesel"),
    ADD_PAYCHECK("add_paycheck"),
    MAINTENANCE_RECEIPT("maintenance"),
    EXPENSE_RECEIPT("misc_expenses"),
}

object SharedImportCatalog {

    val kinds: List<SharedImportKind> = SharedImportKind.entries

    fun accepts(kind: SharedImportKind, mime: String?, fileName: String?): Boolean = when (kind) {
        SharedImportKind.LOAD -> FuelFileTypes.isLoadDocument(mime, fileName)

        SharedImportKind.RATE_CONFIRMATION -> FuelFileTypes.isRateConfirmation(mime, fileName)

        SharedImportKind.DIESEL ->
            FuelFileTypes.isSpreadsheet(mime, fileName) || FuelFileTypes.isImage(mime, fileName)

        SharedImportKind.PAYCHECK -> FuelFileTypes.isPaycheck(mime, fileName)

        SharedImportKind.MAINTENANCE, SharedImportKind.EXPENSE -> FuelFileTypes.isImage(mime, fileName)
    }

    fun destination(kind: SharedImportKind, mime: String?, fileName: String?): ImportDestination? {
        if (!accepts(kind, mime, fileName)) return null
        return target(kind, mime, fileName)
    }

    /** A fuel share that already passed the spreadsheet check opens the diesel workbook import. */
    fun dieselSpreadsheet(mime: String?, fileName: String?): ImportDestination? {
        val routed = destination(SharedImportKind.DIESEL, mime, fileName)
        return routed?.takeIf { it == ImportDestination.DIESEL_SPREADSHEET }
    }

    private fun target(kind: SharedImportKind, mime: String?, fileName: String?): ImportDestination = when (kind) {
        SharedImportKind.LOAD, SharedImportKind.RATE_CONFIRMATION -> ImportDestination.ADD_LOAD_DOCUMENT
        SharedImportKind.DIESEL -> dieselTarget(mime, fileName)
        SharedImportKind.PAYCHECK -> ImportDestination.ADD_PAYCHECK
        SharedImportKind.MAINTENANCE -> ImportDestination.MAINTENANCE_RECEIPT
        SharedImportKind.EXPENSE -> ImportDestination.EXPENSE_RECEIPT
    }

    private fun dieselTarget(mime: String?, fileName: String?): ImportDestination {
        val spreadsheet = FuelFileTypes.isSpreadsheet(mime, fileName)
        val rows = ImportDestination.DIESEL_SPREADSHEET
        val photo = ImportDestination.DIESEL_RECEIPT
        return if (spreadsheet) rows else photo
    }
}
