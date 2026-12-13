package com.truckerload.presentation.screens.gallery

import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.truckerload.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Total size on disk of these files. Missing files count as zero. */
internal fun galleryStorageBytes(items: List<GalleryMediaRef>): Long =
    items.sumOf { item -> runCatching { File(item.filePath).length() }.getOrDefault(0L) }

/** "Storage: 148 MB · 30 files" for the current tab, measured off the main thread; null while measuring. */
@Composable
internal fun rememberGalleryStorageLine(items: List<GalleryMediaRef>): String? {
    val context = LocalContext.current
    val bytes by produceState<Long?>(initialValue = null, items) {
        value = withContext(Dispatchers.IO) { galleryStorageBytes(items) }
    }
    val measured = bytes ?: return null
    if (items.isEmpty()) return null
    return stringResource(R.string.gallery_storage_line, Formatter.formatShortFileSize(context, measured), items.size)
}
