package com.truckerload.presentation.components

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

fun isPdfAttachment(path: String): Boolean = path.endsWith(".pdf", ignoreCase = true)

@Composable
fun PdfFirstPageThumb(
    path: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val bitmap = produceState<Bitmap?>(initialValue = null, path) {
        value = withContext(Dispatchers.IO) { decodePdfFirstPage(path) }
    }
    val image = bitmap.value ?: return
    Image(
        bitmap = image.asImageBitmap(),
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier,
    )
}

internal fun decodePdfFirstPage(path: String, maxEdgePx: Int = 720): Bitmap? {
    val file = File(path)
    if (!file.isFile) return null
    return runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                if (renderer.pageCount <= 0) {
                    null
                } else {
                    val page = renderer.openPage(0)
                    try {
                        val longEdge = max(page.width, page.height).coerceAtLeast(1)
                        val scale = maxEdgePx.toFloat() / longEdge.toFloat()
                        val width = (page.width * scale).toInt().coerceAtLeast(1)
                        val height = (page.height * scale).toInt().coerceAtLeast(1)
                        val bitmap = createBitmap(width, height)
                        bitmap.eraseColor(android.graphics.Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap
                    } finally {
                        page.close()
                    }
                }
            }
        }
    }.getOrNull()
}
