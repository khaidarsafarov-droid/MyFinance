package com.truckerload.presentation.screens.scanner

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.screens.gallery.PdfPageChrome
import com.truckerload.presentation.screens.gallery.rememberGalleryThumbnail
import com.truckerload.presentation.screens.gallery.rememberPdfPageCount
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.SoftUiShapes
import com.truckerload.utils.ClipboardUtils

@Composable
internal fun ScanPagePreview(path: String, fallbackPageCount: Int) {
    val tc = LocalTruckColors.current
    val rendered = rememberPdfPageCount(path)
    val pageCount = if (rendered > 0) rendered else fallbackPageCount.coerceAtLeast(1)
    var page by remember(path) { mutableIntStateOf(0) }
    val safePage = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    val bitmap = rememberGalleryThumbnail(path, maxEdgePx = 720, pageIndex = safePage)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 220.dp, max = 220.dp)
            .clip(SoftUiShapes.Card)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = stringResource(R.string.scan_preview_cd),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = AppIcons.DocumentScanner,
                contentDescription = stringResource(R.string.scan_preview_cd),
                tint = tc.TextSecondary,
            )
        }
        PdfPageChrome(
            page = safePage,
            pageCount = pageCount,
            onPage = { page = it },
        )
    }
}

@Composable
@Suppress("MaxLineLength")
internal fun ScanResultOverflowMenu(hasOcr: Boolean, ocrText: String, onSaveToPhone: () -> Unit, onOpenGallery: () -> Unit) {
    val brand = LocalBrandPalette.current
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                imageVector = AppIcons.MoreVert,
                contentDescription = stringResource(R.string.scan_more_actions),
                tint = brand.goldOnHero,
            )
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = brand.card,
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.scan_save_downloads),
                        color = brand.textPrimary,
                    )
                },
                onClick = {
                    open = false
                    onSaveToPhone()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.scan_copy_ocr),
                        color = if (hasOcr) brand.textPrimary else brand.textTertiary,
                    )
                },
                enabled = hasOcr,
                onClick = {
                    open = false
                    ClipboardUtils.copyTextWithToast(context, ocrText)
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.scan_open_gallery),
                        color = brand.textPrimary,
                    )
                },
                onClick = {
                    open = false
                    onOpenGallery()
                },
            )
        }
    }
}
