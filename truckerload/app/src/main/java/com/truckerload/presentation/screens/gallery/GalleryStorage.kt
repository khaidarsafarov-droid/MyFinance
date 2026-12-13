package com.truckerload.presentation.screens.gallery

import android.text.format.Formatter
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.theme.LocalTruckColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import com.truckerload.presentation.components.TlTextButton as TextButton

/** Total size on disk of these files. Missing files count as zero. */
internal fun galleryStorageBytes(items: List<GalleryMediaRef>): Long =
    items.sumOf { item -> runCatching { File(item.filePath).length() }.getOrDefault(0L) }

/** The one-line storage summary with a Clean up button (iOS GalleryStorageBar). */
@Composable
internal fun GalleryStorageBar(line: String, onCleanUp: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = line,
            style = MaterialTheme.typography.bodySmall,
            color = LocalTruckColors.current.TextSecondary,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onCleanUp) { Text(stringResource(R.string.gallery_clean_up)) }
    }
}

/** "Storage: 148 MB · 30 files" for photos and scans together, measured off the main thread; null while measuring. */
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
