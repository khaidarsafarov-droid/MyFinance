@file:Suppress("MaxLineLength")

package com.truckerload.share

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.core.content.FileProvider
import com.truckerload.domain.importing.DieselSpreadsheetParser
import com.truckerload.domain.share.ShareImportIndex
import com.truckerload.domain.share.SharePayloadPolicy
import com.truckerload.domain.share.ShareTextBundle
import com.truckerload.domain.share.SharedFileFormat
import com.truckerload.domain.share.SmartFileClassifier
import com.truckerload.domain.share.SmartFileInput
import com.truckerload.domain.share.SmartFilePreviewFault
import com.truckerload.domain.share.SmartFileVerdict
import com.truckerload.utils.LoadDocumentTextExtractor
import java.io.File
import java.io.InputStream

internal data class ShareKeptFile(
    val path: String,
    val displayName: String,
    val mime: String,
    val format: SharedFileFormat,
    val text: String,
)

internal sealed class ShareOutcome {
    /** Staged files ready for preview. Nothing has been written to the journal. */
    data class Preview(val files: List<ShareKeptFile>, val verdict: SmartFileVerdict, val pageCount: Int) : ShareOutcome()

    data object TooLarge : ShareOutcome()
    data object Unreadable : ShareOutcome()
    data object Unsupported : ShareOutcome()
}

/**
 * Copies the share, extracts text, and classifies it for the preview screen.
 * Never inserts a load or any other journal row.
 */
internal class ShareImportPipeline(
    private val context: Context,
    private val index: ShareImportIndex,
    private val extractor: LoadDocumentTextExtractor = LoadDocumentTextExtractor(context),
    private val existingTripId: suspend (String) -> String? = { null },
) {
    private val inbox = ShareInbox(context)

    suspend fun run(inbound: ShareInbound): ShareOutcome {
        inbox.prepare()
        val pieces = collect(inbound)
        if (pieces.items.isEmpty()) {
            return when {
                pieces.sawTooLarge -> ShareOutcome.TooLarge
                pieces.sawUnsupported -> ShareOutcome.Unsupported
                else -> ShareOutcome.Unreadable
            }
        }
        val files = pieces.items.map { keep(it) }
        val first = files.first()
        val combined = files.joinToString("\n\n") { it.text }
        val hash = pieces.items.joinToString("|") { it.hash }
        val fault = files.firstNotNullOfOrNull { pdfFault(File(it.path), it.format) }
        val input = SmartFileInput(
            text = combined.ifBlank { first.text },
            fileName = first.displayName,
            format = first.format,
            fileHash = hash.ifBlank { pieces.items.first().hash },
            dieselSheet = pieces.items.any { dieselSheet(it) },
            previewFault = fault,
        )
        val scored = SmartFileClassifier.classify(input, index = index)
        val trip = com.truckerload.domain.share.ShareLoadClassifier.read(input.text, input.fileName).loadNumber
        val tripHit = trip.takeIf { it.isNotBlank() }?.let { existingTripId(it) }
        val verdict = if (scored.duplicate == null && tripHit != null) {
            scored.copy(duplicate = com.truckerload.domain.share.SmartFileDuplicate(tripHit, "trip"))
        } else {
            scored
        }
        return ShareOutcome.Preview(
            files = files,
            verdict = verdict,
            pageCount = pageCount(File(first.path), first.format),
        )
    }

    private fun keep(piece: Piece): ShareKeptFile {
        val source = piece.file ?: writeText(piece.text)
        val kept = inbox.keep(source, piece.label, piece.mime)
        return ShareKeptFile(
            path = kept.absolutePath,
            displayName = piece.label,
            mime = piece.mime,
            format = piece.format,
            text = piece.text,
        )
    }

    private fun dieselSheet(piece: Piece): Boolean {
        val file = piece.file
        if (file == null || piece.format != SharedFileFormat.XLSX) return false
        return runCatching { DieselSpreadsheetParser.parse(file.readBytes(), piece.label) }.isSuccess
    }

    private suspend fun collect(inbound: ShareInbound): Collected {
        if (inbound.streams.isEmpty()) {
            val text = inbound.text.trim()
            if (text.isBlank()) return Collected(emptyList(), sawTooLarge = false, sawUnsupported = false)
            val hash = SharePayloadPolicy.sha256(text.toByteArray(Charsets.UTF_8))
            return Collected(
                listOf(
                    Piece(
                        text = text,
                        file = null,
                        hash = hash,
                        mime = "text/plain",
                        label = "shared.txt",
                        format = SharedFileFormat.TEXT,
                    ),
                ),
                sawTooLarge = false,
                sawUnsupported = false,
            )
        }
        var sawTooLarge = false
        var sawUnsupported = false
        val items = mutableListOf<Piece>()
        inbound.streams.forEachIndexed { index, uri ->
            when (val copy = inbox.copy(uri, index, inbound.mimeType)) {
                is ShareCopy.Ok -> {
                    val extracted = readCopied(copy)
                    items += Piece(
                        text = merge(inbound.text, extracted),
                        file = copy.file,
                        hash = copy.hash,
                        mime = copy.mime,
                        label = copy.label,
                        format = copy.format,
                    )
                }

                ShareCopy.TooLarge -> sawTooLarge = true

                ShareCopy.Unsupported -> sawUnsupported = true

                ShareCopy.Rejected -> Unit
            }
        }
        return Collected(items, sawTooLarge, sawUnsupported)
    }

    private suspend fun readCopied(copy: ShareCopy.Ok): String {
        val plain = copy.mime == "text/plain" ||
            copy.format == SharedFileFormat.CSV ||
            copy.format == SharedFileFormat.TEXT
        return if (plain) {
            runCatching { copy.file.readText().take(ShareTextBundle.BODY_CAP) }.getOrDefault("")
        } else {
            extractor.extract(fileUri(copy.file), copy.mime).getOrDefault("").take(ShareTextBundle.BODY_CAP)
        }
    }

    private fun fileUri(file: File) = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file,
    )

    private fun writeText(text: String): File {
        val file = File(context.cacheDir, "share-inbox/note.txt")
        file.parentFile?.mkdirs()
        file.writeText(text)
        return file
    }

    private fun merge(shared: String, extracted: String): String = when {
        shared.isBlank() -> extracted
        extracted.isBlank() || extracted.contains(shared.take(MERGE_PREFIX)) -> extracted
        else -> shared + "\n" + extracted
    }

    private data class Piece(
        val text: String,
        val file: File?,
        val hash: String,
        val mime: String,
        val label: String,
        val format: SharedFileFormat,
    )

    private data class Collected(val items: List<Piece>, val sawTooLarge: Boolean, val sawUnsupported: Boolean)

    private companion object {
        const val MERGE_PREFIX = 80
    }
}

internal fun pdfFault(file: File, format: SharedFileFormat): SmartFilePreviewFault? {
    if (format != SharedFileFormat.PDF || !file.isFile) return null
    val header = runCatching { file.inputStream().use { readHeader(it) } }
        .getOrDefault(ByteArray(0))
    val magicOk = header.size >= PDF_MAGIC_BYTES &&
        String(header, Charsets.US_ASCII).startsWith("%PDF")
    return if (!magicOk) SmartFilePreviewFault.CORRUPT else renderFault(file)
}

private fun renderFault(file: File): SmartFilePreviewFault? {
    val descriptor = runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }.getOrNull()
    return if (descriptor == null) {
        SmartFilePreviewFault.CORRUPT
    } else {
        runCatching {
            PdfRenderer(descriptor).use { renderer ->
                if (renderer.pageCount <= 0) SmartFilePreviewFault.CORRUPT else null
            }
        }.getOrElse { error ->
            runCatching { descriptor.close() }
            passwordOrCorrupt(error)
        }
    }
}

private fun passwordOrCorrupt(error: Throwable): SmartFilePreviewFault {
    val message = error.message.orEmpty().lowercase()
    val locked = error is SecurityException || message.contains("password") || message.contains("encrypted")
    return if (locked) SmartFilePreviewFault.PASSWORD else SmartFilePreviewFault.CORRUPT
}

internal fun pageCount(file: File, format: SharedFileFormat): Int {
    if (format != SharedFileFormat.PDF || !file.isFile) return 1
    return runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer -> renderer.pageCount.coerceAtLeast(0) }
        }
    }.getOrDefault(0)
}

private fun readHeader(input: InputStream): ByteArray {
    val header = ByteArray(PDF_HEADER_BYTES)
    val read = input.read(header)
    return if (read <= 0) ByteArray(0) else header.copyOf(read)
}

private const val PDF_HEADER_BYTES = 8
private const val PDF_MAGIC_BYTES = 4

internal fun discardStagedFiles(files: List<ShareKeptFile>) {
    files.forEach { kept ->
        val file = File(kept.path)
        if (file.isFile && file.absolutePath.contains("share-inbox")) file.delete()
    }
}
