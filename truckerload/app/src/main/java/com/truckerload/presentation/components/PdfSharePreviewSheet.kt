package com.truckerload.presentation.components

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.createBitmap
import com.truckerload.R
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.pdf.PdfShareFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/** Payload for opening [PdfSharePreviewSheet] before invoking the system share sheet. */
data class PdfPreviewRequest(
    val file: File,
    val title: String,
    val subject: String = title,
    val body: String = "",
    val chooserTitle: String = "",
)

/**
 * Unified full-screen in-app PDF preview modal used across all 7 TruckoRig report screens.
 * Uses a single Mutex-synchronized [PdfRenderer] closed via [DisposableEffect] to avoid OOMs.
 */
@Composable
fun PdfSharePreviewSheet(
    request: PdfPreviewRequest,
    onDismiss: () -> Unit,
    onShare: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val tc = LocalTruckColors.current
    val failedMessage = stringResource(R.string.pdf_preview_share_failed)
    val session = remember(request.file.absolutePath) { PdfRenderSession.open(request.file) }

    DisposableEffect(session) {
        onDispose { session?.close() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = tc.Background,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                PreviewTopBar(
                    title = request.title,
                    pageCount = session?.pageCount ?: 0,
                    onDismiss = onDismiss,
                )
                PreviewPagesBody(
                    session = session,
                    modifier = Modifier.weight(1f),
                )
                PreviewBottomBar(
                    enabled = session != null && session.pageCount > 0,
                    onShare = {
                        runCatching {
                            if (onShare != null) {
                                onShare()
                            } else {
                                PdfShareFiles.sharePdf(
                                    context = context,
                                    file = request.file,
                                    subject = request.subject,
                                    body = request.body,
                                    chooserTitle = request.chooserTitle.ifBlank {
                                        context.getString(R.string.pdf_preview_share)
                                    },
                                )
                            }
                        }.onFailure {
                            Toast.makeText(context, failedMessage, Toast.LENGTH_LONG).show()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun PreviewTopBar(
    title: String,
    pageCount: Int,
    onDismiss: () -> Unit,
) {
    val tc = LocalTruckColors.current
    Surface(
        color = tc.CardBackground,
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = AppIcons.Close,
                    contentDescription = stringResource(R.string.pdf_preview_close),
                    tint = tc.TextPrimary,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = tc.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (pageCount > 0) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.smart_preview_page_count,
                            pageCount,
                            pageCount,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = tc.AccentPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewPagesBody(
    session: PdfRenderSession?,
    modifier: Modifier = Modifier,
) {
    val tc = LocalTruckColors.current
    if (session == null || session.pageCount <= 0) {
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.pdf_preview_load_error),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.TextSecondary,
            )
        }
        return
    }
    val indices = remember(session.pageCount) { (0 until session.pageCount).toList() }
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(indices, key = { it }) { pageIndex ->
            PreviewPageCard(
                session = session,
                pageIndex = pageIndex,
                totalPages = session.pageCount,
            )
        }
    }
}

@Composable
private fun PreviewPageCard(
    session: PdfRenderSession,
    pageIndex: Int,
    totalPages: Int,
) {
    val tc = LocalTruckColors.current
    val bitmap by produceState<Bitmap?>(initialValue = null, session, pageIndex) {
        value = withContext(Dispatchers.IO) { session.renderPage(pageIndex) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val shape = RoundedCornerShape(10.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(androidx.compose.ui.graphics.Color.White)
                .border(1.dp, tc.Divider, shape),
            contentAlignment = Alignment.Center,
        ) {
            val image = bitmap
            if (image != null) {
                Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = stringResource(R.string.smart_preview_pdf_page, pageIndex + 1),
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = tc.AccentPrimary,
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.pdf_preview_page_indicator, pageIndex + 1, totalPages),
            style = MaterialTheme.typography.labelSmall,
            color = tc.TextSecondary,
            modifier = Modifier.align(Alignment.End),
        )
    }
}

@Composable
private fun PreviewBottomBar(
    enabled: Boolean,
    onShare: () -> Unit,
) {
    val tc = LocalTruckColors.current
    Surface(
        color = tc.CardBackground,
        tonalElevation = 4.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            TlButton(
                onClick = onShare,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = AppIcons.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.pdf_preview_share))
            }
        }
    }
}

private class PdfRenderSession(
    private val descriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
) {
    val pageCount: Int = renderer.pageCount
    private val mutex = Mutex()
    @Volatile
    private var closed = false

    suspend fun renderPage(index: Int, maxEdgePx: Int = 1400): Bitmap? = mutex.withLock {
        if (closed || index !in 0 until pageCount) return null
        runCatching {
            val page = renderer.openPage(index)
            try {
                val longEdge = max(page.width, page.height).coerceAtLeast(1)
                val scale = maxEdgePx.toFloat() / longEdge.toFloat()
                val width = (page.width * scale).toInt().coerceAtLeast(1)
                val height = (page.height * scale).toInt().coerceAtLeast(1)
                createBitmap(width, height).apply {
                    eraseColor(Color.WHITE)
                    page.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            } finally {
                page.close()
            }
        }.getOrNull()
    }

    fun close() {
        if (closed) return
        closed = true
        runCatching { renderer.close() }
        runCatching { descriptor.close() }
    }

    companion object {
        fun open(file: File): PdfRenderSession? {
            if (!file.isFile) return null
            return runCatching {
                val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(descriptor)
                PdfRenderSession(descriptor, renderer)
            }.getOrNull()
        }
    }
}
