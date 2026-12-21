package com.truckerload.presentation.screens.gallery

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.motion.DepthModalBottomSheet
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.LastBackup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlTextButton as TextButton

/** What the sheet shows, measured off the main thread. */
private data class CleanupMeasure(
    val usage: GalleryCleanup.Usage,
    val oldPhotos: List<GalleryMediaRef>,
    val oldScans: List<GalleryMediaRef>,
    val oldBytes: Long,
    val needsBackup: Boolean,
) {
    val oldCount: Int get() = oldPhotos.size + oldScans.size
}

private fun fileBytes(item: GalleryMediaRef): Long = runCatching { File(item.filePath).length() }.getOrDefault(0L)

/**
 * Storage used by photos and scans, and a delete for files older than 12 months. Asks for a
 * backup first when there is none in the last 7 days. Same flow as the iOS Clean up sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod")
internal fun GalleryCleanupSheet(
    photos: List<GalleryMediaRef>,
    scans: List<GalleryMediaRef>,
    onDelete: (photoIds: List<String>, scanIds: List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val tc = LocalTruckColors.current
    var confirming by rememberSaveable { mutableStateOf(false) }
    var deletedCount by rememberSaveable { mutableStateOf<Int?>(null) }
    val measure by produceState<CleanupMeasure?>(initialValue = null, photos, scans) {
        value = withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val cutoff = GalleryCleanup.cutoffMillis(now)
            val oldPhotos = GalleryCleanup.olderThan(photos, cutoff)
            val oldScans = GalleryCleanup.olderThan(scans, cutoff)
            CleanupMeasure(
                usage = GalleryCleanup.usage(photos, scans, ::fileBytes),
                oldPhotos = oldPhotos,
                oldScans = oldScans,
                oldBytes = (oldPhotos + oldScans).sumOf(::fileBytes),
                needsBackup = GalleryCleanup.needsBackup(LastBackup.newestMillis(context), now),
            )
        }
    }
    fun size(bytes: Long): String = Formatter.formatShortFileSize(context, bytes)

    DepthModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LocalBrandPalette.current.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.gallery_clean_up),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = tc.TextPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.gallery_cleanup_storage_title),
                style = MaterialTheme.typography.labelLarge,
                color = tc.TextSecondary,
            )
            val current = measure
            if (current != null) {
                val usage = current.usage
                UsageRow(stringResource(R.string.gallery_tab_photos), usage.photoBytes, usage.photoCount, ::size)
                UsageRow(stringResource(R.string.gallery_tab_scans), usage.scanBytes, usage.scanCount, ::size)
                HorizontalDivider()
                UsageRow(stringResource(R.string.gallery_cleanup_total), usage.totalBytes, usage.totalCount, ::size)
                if (current.needsBackup) {
                    Text(
                        text = stringResource(R.string.gallery_cleanup_backup_first),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Button(
                    onClick = { confirming = true },
                    enabled = current.oldCount > 0,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.gallery_cleanup_old, current.oldCount, size(current.oldBytes)))
                }
                Text(
                    text = stringResource(R.string.gallery_cleanup_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.TextSecondary,
                )
                deletedCount?.let { count ->
                    Text(
                        text = stringResource(R.string.gallery_cleanup_done, count),
                        style = MaterialTheme.typography.bodySmall,
                        color = tc.AccentPrimary,
                    )
                }
                if (confirming) {
                    CleanupConfirmDialog(
                        count = current.oldCount,
                        needsBackup = current.needsBackup,
                        onConfirm = {
                            confirming = false
                            deletedCount = current.oldCount
                            onDelete(current.oldPhotos.map { it.id }, current.oldScans.map { it.id })
                        },
                        onDismiss = { confirming = false },
                    )
                }
            }
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.gallery_cleanup_done_button))
            }
        }
    }
}

@Composable
private fun UsageRow(label: String, bytes: Long, count: Int, size: (Long) -> String) {
    val tc = LocalTruckColors.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val style = MaterialTheme.typography.bodyMedium
        Text(text = label, style = style, color = tc.TextPrimary, modifier = Modifier.weight(1f))
        Text(
            text = stringResource(R.string.gallery_cleanup_value, size(bytes), count),
            style = MaterialTheme.typography.bodyMedium,
            color = tc.TextSecondary,
        )
    }
}

@Composable
private fun CleanupConfirmDialog(count: Int, needsBackup: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val tc = LocalTruckColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.gallery_delete_selected_title), color = tc.TextPrimary) },
        text = {
            Text(
                text = if (needsBackup) {
                    stringResource(R.string.gallery_cleanup_confirm_no_backup)
                } else {
                    pluralStringResource(R.plurals.gallery_delete_selected_message, count, count)
                },
                color = tc.TextSecondary,
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.common_delete)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}
