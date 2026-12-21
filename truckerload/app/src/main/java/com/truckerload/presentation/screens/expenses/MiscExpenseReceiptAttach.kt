@file:Suppress("ktlint")

package com.truckerload.presentation.screens.expenses

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.truckerload.R
import com.truckerload.presentation.components.CameraPermissionDeniedPanel
import com.truckerload.presentation.components.PdfFirstPageThumb
import com.truckerload.presentation.components.isPdfAttachment
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.MiscExpenseReceiptStore
import com.truckerload.utils.ShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton

/**
 * Attach a parking / scales / wash receipt photo — no OCR, just a file to send to the company.
 */
@Suppress("LongMethod")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MiscExpenseReceiptAttachSection(
    receiptPhotoPath: String?,
    initialReceiptPhotoPath: String?,
    enabled: Boolean,
    onReceiptPathChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
    onView: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val tc = LocalTruckColors.current
    val scope = rememberCoroutineScope()
    var pendingCameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraResultReady by rememberSaveable { mutableStateOf(false) }
    var cameraResultSuccess by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var receiptOnDisk by remember { mutableStateOf(false) }

    LaunchedEffect(receiptPhotoPath) {
        val current = receiptPhotoPath
        receiptOnDisk = withContext(Dispatchers.IO) {
            !current.isNullOrBlank() && File(current).isFile
        }
    }

    fun persistUri(uri: Uri) {
        scope.launch {
            busy = true
            val previousUnsaved = receiptPhotoPath
            val path = withContext(Dispatchers.IO) {
                val next = MiscExpenseReceiptStore.persistFromUri(
                    context = context,
                    source = uri,
                    previousPath = null,
                )
                if (next != null && !previousUnsaved.isNullOrBlank() && previousUnsaved != initialReceiptPhotoPath) {
                    MiscExpenseReceiptStore.deleteIfManaged(context, previousUnsaved)
                }
                next
            }
            busy = false
            if (path != null) onReceiptPathChange(path)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success ->
        cameraResultSuccess = success
        cameraResultReady = true
    }

    LaunchedEffect(cameraResultReady, pendingCameraPath) {
        if (!cameraResultReady || pendingCameraPath.isNullOrBlank()) return@LaunchedEffect
        val path = pendingCameraPath ?: return@LaunchedEffect
        val success = cameraResultSuccess
        val kept = withContext(Dispatchers.IO) {
            val file = File(path)
            val good = success && file.isFile && file.length() > 0L
            if (!good && file.exists()) file.delete()
            if (good) path else null
        }
        cameraResultReady = false
        pendingCameraPath = null
        if (kept == null) return@LaunchedEffect
        val previous = receiptPhotoPath
        if (!previous.isNullOrBlank() && previous != initialReceiptPhotoPath && previous != kept) {
            withContext(Dispatchers.IO) {
                MiscExpenseReceiptStore.deleteIfManaged(context, previous)
            }
        }
        onReceiptPathChange(kept)
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri -> if (uri != null) persistUri(uri) }

    fun launchCamera() {
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                MiscExpenseReceiptStore.createCameraCaptureFile(context)
            }
            pendingCameraPath = file.absolutePath
            cameraResultReady = false
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            takePictureLauncher.launch(uri)
        }
    }

    var cameraDenied by remember { mutableStateOf(false) }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            cameraDenied = false
            launchCamera()
        } else {
            cameraDenied = true
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.misc_expense_receipt_hint),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
        )

        if (cameraDenied) {
            CameraPermissionDeniedPanel(
                onContinueWithoutPhoto = { cameraDenied = false },
                onOpenLibrary = {
                    cameraDenied = false
                    galleryLauncher.launch("image/*")
                },
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.CAMERA,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        launchCamera()
                    } else {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp),
                enabled = enabled && !busy,
            ) {
                Icon(AppIcons.PhotoCamera, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.misc_expense_receipt_camera))
            }
            OutlinedButton(
                onClick = { galleryLauncher.launch("image/*") },
                modifier = Modifier.heightIn(min = 48.dp),
                enabled = enabled && !busy,
            ) {
                Icon(AppIcons.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.misc_expense_receipt_gallery))
            }
        }

        val path = receiptPhotoPath
        if (!path.isNullOrBlank() && receiptOnDisk) {
            val previewMod = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(12.dp))
                .let { m -> if (onView != null) m.clickable { onView(path) } else m }
            if (isPdfAttachment(path)) {
                PdfFirstPageThumb(
                    path = path,
                    contentDescription = stringResource(R.string.misc_expense_receipt_attached),
                    modifier = previewMod,
                    contentScale = ContentScale.Fit,
                )
            } else {
            AsyncImage(
                model = File(path),
                contentDescription = stringResource(R.string.misc_expense_receipt_attached),
                contentScale = ContentScale.Crop,
                modifier = previewMod,
            )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = File(path).name.ifBlank {
                        stringResource(R.string.misc_expense_receipt_attached)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = tc.Success,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    TlTextButton(
                        onClick = {
                            ShareHelper(context).sharePhoto(File(path))
                        },
                        enabled = enabled && !busy,
                    ) {
                        Text(stringResource(R.string.misc_expense_receipt_share))
                    }
                    TlTextButton(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    if (path != initialReceiptPhotoPath) {
                                        MiscExpenseReceiptStore.deleteIfManaged(context, path)
                                    }
                                }
                                onReceiptPathChange(null)
                            }
                        },
                        enabled = enabled && !busy,
                    ) {
                        Text(
                            text = stringResource(R.string.misc_expense_receipt_remove),
                            color = tc.AccentExpense,
                        )
                    }
                }
            }
        }
    }
}
