package com.truckerload.presentation.screens.scanner

import android.content.Context
import com.truckerload.R
import com.truckerload.domain.model.ScanDocumentCategory
import com.truckerload.domain.share.ShareImportDestination
import com.truckerload.domain.share.SharedFileFormat
import com.truckerload.presentation.navigation.Routes
import com.truckerload.share.ShareKeptFile
import com.truckerload.share.ShareOnceStore

/**
 * Scan -> record: a scanned rate con, fuel receipt or settlement opens the matching add screen
 * with the scan (PDF + recognized text) handed over, so the driver reviews fields instead of
 * retyping them. Same path as a file shared from another app.
 */
object ScanEntryHandoff {
    data class Target(val destination: ShareImportDestination, val route: String, val labelRes: Int)

    fun target(category: ScanDocumentCategory): Target? = when (category) {
        ScanDocumentCategory.LOAD -> Target(ShareImportDestination.ADD_LOAD, Routes.ADD_LOAD, R.string.scan_create_load)

        ScanDocumentCategory.DIESEL ->
            Target(ShareImportDestination.DIESEL_RECEIPT, Routes.ADD_DIESEL, R.string.scan_create_diesel)

        ScanDocumentCategory.PAYCHECK ->
            Target(ShareImportDestination.ADD_PAYCHECK, Routes.ADD_PAYCHECK, R.string.scan_create_paycheck)

        ScanDocumentCategory.MAINTENANCE ->
            Target(ShareImportDestination.MAINTENANCE, Routes.MAINTENANCE, R.string.scan_create_repair)

        ScanDocumentCategory.EXPENSE ->
            Target(ShareImportDestination.MISC_EXPENSES, Routes.MISC_EXPENSES, R.string.scan_create_expense)

        else -> null
    }

    /** Stores the hand-off for [target]'s screen; returns the route to open. */
    internal fun handOff(context: Context, pending: PendingScan, target: Target): String {
        val kept = ShareKeptFile(
            path = pending.file.absolutePath,
            displayName = pending.file.name,
            mime = "application/pdf",
            format = SharedFileFormat.PDF,
            text = pending.ocrText,
        )
        ShareOnceStore(context).saveHandoff(target.destination, listOf(kept))
        return target.route
    }
}
