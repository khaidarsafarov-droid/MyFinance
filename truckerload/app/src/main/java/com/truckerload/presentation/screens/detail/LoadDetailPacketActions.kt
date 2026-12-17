package com.truckerload.presentation.screens.detail

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.data.local.entities.PhotoEntity
import com.truckerload.data.local.entities.ScanEntity
import com.truckerload.presentation.components.TlOutlinedButton
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.utils.ShareHelper
import java.io.File

/** Mime types offered by the File / PDF picker: broker PDFs and photos from Files or Downloads. */
internal val LOAD_DOCUMENT_MIME_TYPES = arrayOf("application/pdf", "image/*")

/** Every linked photo and scan path for the one-tap packet, without duplicates or blanks. */
internal fun sharePacketPaths(photos: List<PhotoEntity>, scans: List<ScanEntity>): List<String> =
    (photos.map { it.filePath } + scans.map { it.filePath }).filter { it.isNotBlank() }.distinct()

/**
 * GB-137 area 2 #7: attach a PDF or image from storage, and send all of the load's papers at once
 * (dispatcher or factoring). The copy is filed as a LOAD scan linked to this load.
 */
@Composable
internal fun LoadDetailPacketActions(
    photos: List<PhotoEntity>,
    scans: List<ScanEntity>,
    onImportFile: (Uri, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportFile(uri, context.contentResolver.getType(uri))
    }
    val paths = sharePacketPaths(photos, scans)
    val nothing = stringResource(R.string.load_detail_packet_empty)
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TlOutlinedButton(onClick = { picker.launch(LOAD_DOCUMENT_MIME_TYPES) }, modifier = Modifier.weight(1f)) {
            Icon(AppIcons.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.load_detail_import_file), modifier = Modifier.padding(start = 8.dp))
        }
        TlOutlinedButton(
            onClick = {
                val files = paths.map(::File).filter { it.isFile }
                if (files.isEmpty()) {
                    Toast.makeText(context, nothing, Toast.LENGTH_SHORT).show()
                } else {
                    runCatching { ShareHelper(context).shareDocuments(files) }
                }
            },
            modifier = Modifier.weight(1f),
        ) {
            Icon(AppIcons.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.load_detail_share_packet), modifier = Modifier.padding(start = 8.dp))
        }
    }
}
