@file:Suppress("MaxLineLength")

package com.truckerload.share

import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.truckerload.R
import com.truckerload.domain.importing.XlsxWorkbookReader
import com.truckerload.domain.share.SharedFileFormat
import com.truckerload.domain.share.SmartFilePreviewFault
import java.io.File

@Composable
internal fun DocumentPreviewBody(file: ShareKeptFile, pageCount: Int, fault: SmartFilePreviewFault?, modifier: Modifier = Modifier) {
    when {
        fault != null -> PreviewFault(fault, modifier)

        file.format == SharedFileFormat.PDF -> DocumentPreviewPdf(file.path, pageCount, modifier)

        file.format == SharedFileFormat.IMAGE -> ZoomableImage(file.path, modifier)

        file.format == SharedFileFormat.XLS -> Text(
            text = stringResource(R.string.share_type_xls_hint),
            style = MaterialTheme.typography.bodyLarge,
            modifier = modifier.padding(8.dp),
        )

        else -> SheetOrTextPreview(file, modifier)
    }
}

@Composable
private fun PreviewFault(fault: SmartFilePreviewFault, modifier: Modifier) {
    val message = when (fault) {
        SmartFilePreviewFault.CORRUPT -> R.string.smart_preview_pdf_corrupt
        SmartFilePreviewFault.PASSWORD -> R.string.smart_preview_pdf_password
    }
    Text(
        text = stringResource(message),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.error,
        modifier = modifier.padding(8.dp),
    )
}

@Composable
private fun ZoomableImage(path: String, modifier: Modifier) {
    var scale by remember { mutableFloatStateOf(1f) }
    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(path) {
                detectTransformGestures { _, _, zoom, _ ->
                    scale = (scale * zoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
                }
            },
    ) {
        AsyncImage(
            model = File(path),
            contentDescription = stringResource(R.string.smart_preview_image),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(scaleX = scale, scaleY = scale),
        )
    }
}

@Composable
private fun SheetOrTextPreview(file: ShareKeptFile, modifier: Modifier) {
    val body = previewText(file)
    Text(
        text = body.ifBlank { stringResource(R.string.smart_preview_empty) },
        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(4.dp),
    )
}

private fun previewText(file: ShareKeptFile): String {
    val sheet = if (file.format == SharedFileFormat.XLSX) sheetPreview(file.path) else ""
    return when {
        sheet.isNotBlank() -> sheet
        file.text.isNotBlank() -> file.text.take(PREVIEW_CHARS)
        else -> runCatching { File(file.path).readText().take(PREVIEW_CHARS) }.getOrDefault("")
    }
}

private fun sheetPreview(path: String): String = runCatching {
    XlsxWorkbookReader.readAllSheets(File(path).readBytes())
        .firstOrNull()
        .orEmpty()
        .take(PREVIEW_ROWS)
        .joinToString("\n") { row -> row.joinToString("  |  ") }
}.getOrDefault("")

private const val PREVIEW_ROWS = 40
private const val PREVIEW_CHARS = 12_000
private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 5f
