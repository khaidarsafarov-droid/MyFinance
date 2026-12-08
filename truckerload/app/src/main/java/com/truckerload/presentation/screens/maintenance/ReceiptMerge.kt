package com.truckerload.presentation.screens.maintenance

import com.truckerload.domain.parser.ServiceReceiptTextParser
import com.truckerload.utils.MaintenanceReceiptFiles
import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal data class ReceiptMerge(
    val existing: ArchiveDraft,
    val alreadyOpen: Boolean,
    val photoPath: String,
    val rawText: String,
    val parsed: ServiceReceiptTextParser.ParseResult,
    val taxLabel: String,
)

internal fun mergeReceiptParse(merge: ReceiptMerge): ArchiveDraft {
    val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
    val parsedLines = linesFromParse(merge.parsed, merge.taxLabel)
    if (!merge.alreadyOpen) {
        return ArchiveDraft(
            serviceName = merge.parsed.serviceName.orEmpty(),
            serviceDate = merge.parsed.date ?: today,
            lines = parsedLines,
            photoPath = merge.photoPath,
            ocrText = merge.rawText,
        )
    }
    val keepLines = merge.existing.lines.any { it.description.isNotBlank() || it.amount.isNotBlank() }
    if (merge.existing.photoPath != merge.photoPath) {
        discardUnsavedReceipt(merge.existing.photoPath, merge.existing.originalPhotoPath)
    }
    return merge.existing.copy(
        serviceName = merge.existing.serviceName.ifBlank { merge.parsed.serviceName.orEmpty() },
        serviceDate = merge.existing.serviceDate.ifBlank { merge.parsed.date ?: today },
        lines = if (keepLines) merge.existing.lines else parsedLines,
        photoPath = merge.photoPath,
        ocrText = merge.rawText,
    )
}

internal fun linesFromParse(
    parsed: ServiceReceiptTextParser.ParseResult,
    taxLabel: String,
): List<ArchiveLineDraft> {
    val items = parsed.lineItems
    if (items.isEmpty()) {
        return listOf(
            ArchiveLineDraft(
                description = parsed.descriptionHint.orEmpty(),
                amount = ArchiveDraft.formatAmount(parsed.amount ?: 0.0),
            ),
        )
    }
    return items.map { item ->
        val name = if (item.description == ServiceReceiptTextParser.TAX_LINE) taxLabel else item.description
        ArchiveLineDraft(description = name, amount = ArchiveDraft.formatAmount(item.amount))
    }
}

internal fun discardUnsavedReceipt(path: String?, original: String?) {
    if (path.isNullOrBlank() || path == original) return
    MaintenanceReceiptFiles.deleteQuietly(path)
}
