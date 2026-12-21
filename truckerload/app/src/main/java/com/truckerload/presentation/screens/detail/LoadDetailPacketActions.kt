package com.truckerload.presentation.screens.detail

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.data.local.entities.PhotoEntity
import com.truckerload.data.local.entities.ScanEntity
import com.truckerload.domain.model.Load
import com.truckerload.presentation.components.PdfPreviewRequest
import com.truckerload.presentation.components.PdfSharePreviewSheet
import com.truckerload.presentation.components.TlOutlinedButton
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.utils.BrandConstants
import com.truckerload.utils.ShareHelper
import com.truckerload.utils.pdf.LoadDetailPdfMapper
import com.truckerload.utils.pdf.PdfBoxEngine
import com.truckerload.utils.pdf.PdfShareFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Mime types offered by the File / PDF picker: broker PDFs and photos from Files or Downloads. */
internal val LOAD_DOCUMENT_MIME_TYPES = arrayOf("application/pdf", "image/*")

/** Every linked photo and scan path for the one-tap packet, without duplicates or blanks. */
internal fun sharePacketPaths(photos: List<PhotoEntity>, scans: List<ScanEntity>): List<String> =
    (photos.map { it.filePath } + scans.map { it.filePath }).filter { it.isNotBlank() }.distinct()

/**
 * GB-137 area 2 #7 + Load PDF Share: attach a PDF/image, share all load documents as a packet,
 * or generate and preview a formatted PDF summary for this load (always available).
 */
@Composable
internal fun LoadDetailPacketActions(
    load: Load,
    photos: List<PhotoEntity>,
    scans: List<ScanEntity>,
    onImportFile: (Uri, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportFile(uri, context.contentResolver.getType(uri))
    }
    val paths = sharePacketPaths(photos, scans)
    val nothing = stringResource(R.string.load_detail_packet_empty)
    val pdfFailed = stringResource(R.string.load_detail_pdf_failed)
    var buildingPdf by remember { mutableStateOf(false) }
    var previewPdf by remember { mutableStateOf<PdfPreviewRequest?>(null) }

    previewPdf?.let { request ->
        PdfSharePreviewSheet(
            request = request,
            onDismiss = { previewPdf = null },
        )
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        TlOutlinedButton(
            onClick = {
                if (buildingPdf) return@TlOutlinedButton
                buildingPdf = true
                scope.launch {
                    val file = runCatching {
                        withContext(Dispatchers.IO) {
                            val spec = LoadDetailPdfMapper.build(context, load)
                            val bytes = PdfBoxEngine.render(context, spec)
                            val idSlug = load.tripId.ifBlank { load.id }
                            PdfShareFiles.writePreviewPdf(
                                context = context,
                                fileBaseName = "${BrandConstants.FILE_PREFIX}_Load_$idSlug",
                                bytes = bytes,
                            )
                        }
                    }.getOrNull()
                    buildingPdf = false
                    if (file == null) {
                        Toast.makeText(context, pdfFailed, Toast.LENGTH_SHORT).show()
                    } else {
                        val tripLabel = load.tripId.ifBlank { load.id }
                        previewPdf = PdfPreviewRequest(
                            file = file,
                            title = context.getString(R.string.pdf_load_detail_title, tripLabel),
                            subject = file.nameWithoutExtension,
                        )
                    }
                }
            },
            enabled = !buildingPdf,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (buildingPdf) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Icon(AppIcons.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Text(stringResource(R.string.load_detail_share_pdf), modifier = Modifier.padding(start = 8.dp))
        }
    }
}
