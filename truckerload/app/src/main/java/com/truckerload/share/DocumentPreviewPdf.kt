package com.truckerload.share

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.truckerload.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

@Composable
internal fun DocumentPreviewPdf(path: String, pageCount: Int, modifier: Modifier = Modifier) {
    val pages = (0 until pageCount.coerceAtLeast(0)).toList()
    Column(modifier = modifier) {
        Text(
            text = pluralStringResource(
                R.plurals.smart_preview_page_count,
                pageCount.coerceAtLeast(0),
                pageCount.coerceAtLeast(0),
            ),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(pages) { index ->
                PdfPageImage(path = path, pageIndex = index)
            }
        }
    }
}

@Composable
private fun PdfPageImage(path: String, pageIndex: Int) {
    val bitmap = produceState<Bitmap?>(initialValue = null, path, pageIndex) {
        value = withContext(Dispatchers.IO) { renderPdfPage(path, pageIndex) }
    }
    val image = bitmap.value
    if (image != null) {
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = stringResource(R.string.smart_preview_pdf_page, pageIndex + 1),
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

internal fun renderPdfPage(path: String, pageIndex: Int, maxEdgePx: Int = 1400): Bitmap? {
    val file = File(path)
    if (!file.isFile) return null
    return runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                if (renderer.pageCount <= 0) {
                    null
                } else {
                    val page = renderer.openPage(pageIndex.coerceIn(0, renderer.pageCount - 1))
                    try {
                        scalePdfPage(page, maxEdgePx)
                    } finally {
                        page.close()
                    }
                }
            }
        }
    }.getOrNull()
}

private fun scalePdfPage(page: PdfRenderer.Page, maxEdgePx: Int): Bitmap {
    val longEdge = max(page.width, page.height).coerceAtLeast(1)
    val scale = maxEdgePx.toFloat() / longEdge.toFloat()
    val width = (page.width * scale).toInt().coerceAtLeast(1)
    val height = (page.height * scale).toInt().coerceAtLeast(1)
    val bitmap = createBitmap(width, height)
    bitmap.eraseColor(android.graphics.Color.WHITE)
    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
    return bitmap
}
