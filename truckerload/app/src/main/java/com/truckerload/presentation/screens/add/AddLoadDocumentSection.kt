package com.truckerload.presentation.screens.add

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.truckerload.R
import com.truckerload.presentation.components.CameraPermissionDeniedPanel
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import java.io.File
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton

@Composable
fun AddLoadDocumentSection(
    extractedText: String,
    documentName: String?,
    isExtracting: Boolean,
    onDocumentPicked: (Uri, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val tc = LocalTruckColors.current
    var pendingCameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    var ocrExpanded by remember(extractedText, documentName) { mutableStateOf(false) }
    var cameraDenied by remember { mutableStateOf(false) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success ->
        val file = pendingCameraPath?.let(::File)
        pendingCameraPath = null
        if (success && file != null && file.exists()) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            onDocumentPicked(uri, "image/jpeg")
        } else {
            file?.delete()
        }
    }

    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri)
            onDocumentPicked(uri, mime)
        }
    }

    fun launchCamera() {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File.createTempFile("load_photo_", ".jpg", dir)
        pendingCameraPath = file.absolutePath
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        takePictureLauncher.launch(uri)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            cameraDenied = false
            launchCamera()
        } else {
            cameraDenied = true
        }
    }

    BentoGlassCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.add_load_document_hint),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
            )
            if (cameraDenied) {
                CameraPermissionDeniedPanel(
                    onContinueWithoutPhoto = { cameraDenied = false },
                    onOpenLibrary = {
                        cameraDenied = false
                        fileLauncher.launch(arrayOf("image/*", "application/pdf"))
                    },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) launchCamera() else permissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    modifier = Modifier.weight(1f).height(44.dp),
                    enabled = !isExtracting,
                ) {
                    Text(stringResource(R.string.add_load_take_photo))
                }
                OutlinedButton(
                    onClick = { fileLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f).height(44.dp),
                    enabled = !isExtracting,
                ) {
                    Text(stringResource(R.string.add_load_choose_file))
                }
            }
            documentName?.let { name ->
                Text(
                    text = stringResource(R.string.add_load_document_name, name),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.TextPrimary,
                )
            }
            if (isExtracting) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.padding(2.dp),
                        strokeWidth = 2.dp,
                        color = tc.AccentPrimary,
                    )
                    Text(
                        stringResource(R.string.add_load_document_reading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tc.TextSecondary,
                    )
                }
            }
            if (extractedText.isNotBlank() && !isExtracting) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { ocrExpanded = !ocrExpanded },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(
                            if (ocrExpanded) R.string.ocr_hide_text else R.string.ocr_show_text,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = tc.AccentPrimary,
                    )
                    Icon(
                        imageVector = if (ocrExpanded) {
                            AppIcons.ExpandLess
                        } else {
                            AppIcons.ExpandMore
                        },
                        contentDescription = null,
                        tint = tc.AccentPrimary,
                    )
                }
                AnimatedVisibility(visible = ocrExpanded) {
                    Text(
                        text = extractedText,
                        style = MaterialTheme.typography.bodySmall,
                        color = tc.TextSecondary,
                    )
                }
            }
        }
    }
}
