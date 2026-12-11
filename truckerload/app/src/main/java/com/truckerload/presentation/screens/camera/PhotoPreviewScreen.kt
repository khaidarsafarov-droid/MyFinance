package com.truckerload.presentation.screens.camera

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.presentation.components.ConfirmDeleteDialog
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.rememberDecodedBitmap
import com.truckerload.utils.PhotoManager
import com.truckerload.utils.ShareHelper
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton
import com.truckerload.presentation.components.TlTextButton as TextButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoPreviewScreen(
    photo: CapturedPhoto,
    onCancel: () -> Unit,
    onRetake: () -> Unit,
    onSaved: () -> Unit,
    onSave: () -> Unit,
    onOpenGallery: () -> Unit = {},
    saveSuccess: Boolean,
    saveError: Boolean = false,
    onSaveErrorShown: () -> Unit = {},
    previewMaxEdgePx: Int = 512,
) {
    val context = LocalContext.current
    val tc = LocalTruckColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val bitmap = rememberDecodedBitmap(photo.file.absolutePath, previewMaxEdgePx)

    LaunchedEffect(saveSuccess) {
        if (saveSuccess) {
            snackbarHostState.showSnackbar(context.getString(R.string.photo_saved))
            onSaved()
        }
    }

    LaunchedEffect(saveError) {
        if (saveError) {
            snackbarHostState.showSnackbar(context.getString(R.string.photo_save_error))
            onSaveErrorShown()
        }
    }

    Scaffold(
        containerColor = com.truckerload.presentation.theme.BentoGlassTheme.ScreenBackground,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            com.truckerload.presentation.components.DashboardHero(
                title = stringResource(R.string.camera),
                showBack = true,
                onBack = onCancel,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = stringResource(R.string.camera),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp)),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = AppIcons.LocationOn,
                    contentDescription = null,
                    tint = tc.TextPrimary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = photo.locationData.cityStateLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tc.TextPrimary,
                )
            }
            if (photo.locationData.zipCode.isNotBlank()) {
                Text(
                    text = photo.locationData.zipCode,
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.TextSecondary,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = AppIcons.CalendarMonth,
                    contentDescription = null,
                    tint = tc.TextPrimary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = PhotoManager.formatDateTime(photo.timestamp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tc.TextPrimary,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = AppIcons.PushPin,
                    contentDescription = null,
                    tint = tc.TextSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = photo.locationData.coordinatesLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.TextSecondary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onRetake,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                    ),
                ) {
                    Text(stringResource(R.string.retake))
                }
                Button(
                    onClick = onSave,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tc.AccentProfit,
                    ),
                ) {
                    Text(stringResource(R.string.common_save))
                }
                Button(
                    onClick = { ShareHelper(context).sharePhoto(photo.file) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tc.AccentPrimary,
                    ),
                ) {
                    Text(stringResource(R.string.share))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenGallery,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.photo_gallery))
                }
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        }
    }
}

@Composable
fun CameraFlowScreen(
    onFinished: () -> Unit,
    onOpenGallery: () -> Unit = {},
    attachLoadId: String? = null,
    attachTripId: String? = null,
    attachLoadDate: String? = null,
    viewModel: CameraViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    when {
        uiState.reviewingBatch -> {
            PhotoBatchReviewScreen(
                photos = uiState.sessionPhotos,
                onAddMore = viewModel::closeBatchReview,
                onRemoveAt = viewModel::requestRemovePhotoAt,
                onSaveAll = viewModel::persistAllPhotos,
                onShare = {
                    viewModel.persistThenShare { files ->
                        ShareHelper(context).sharePhotos(files)
                        viewModel.finishSession()
                        onFinished()
                    }
                },
                onCancel = {
                    viewModel.requestDiscardSession()
                },
                onSaved = {
                    viewModel.clearSaveSuccess()
                    viewModel.finishSession()
                    onFinished()
                },
                saveSuccess = uiState.saveSuccess,
                saveError = uiState.errorMessage == "save_failed" || uiState.errorMessage == "decode_failed",
                onSaveErrorShown = viewModel::clearError,
            )
            if (uiState.pendingRemovePhoto != null) {
                ConfirmDeleteDialog(
                    title = stringResource(R.string.camera_delete_photo_title),
                    message = stringResource(R.string.camera_delete_photo_message),
                    onConfirm = viewModel::confirmRemovePhoto,
                    onDismiss = viewModel::dismissRemovePhoto,
                )
            }
            if (uiState.confirmDiscardUnsaved) {
                DiscardUnsavedPhotosDialog(
                    count = uiState.sessionPhotos.count { !it.savedToDb },
                    onDiscard = {
                        viewModel.confirmDiscardUnsaved()
                        onFinished()
                    },
                    onKeepEditing = viewModel::dismissDiscardConfirm,
                )
            }
            if (uiState.confirmDiscardAttached) {
                AlertDialog(
                    onDismissRequest = viewModel::dismissDiscardConfirm,
                    title = { Text(stringResource(R.string.camera_discard_attached_title)) },
                    text = { Text(stringResource(R.string.camera_discard_attached_message)) },
                    confirmButton = {
                        TextButton(onClick = {
                            viewModel.confirmDiscardSession()
                            onFinished()
                        }) {
                            Text(stringResource(R.string.common_delete))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = viewModel::dismissDiscardConfirm) {
                            Text(stringResource(R.string.common_cancel))
                        }
                    },
                )
            }
        }

        else -> {
            CameraScreen(
                sessionCount = uiState.sessionPhotos.size,
                onOpenBatch = viewModel::openBatchReview,
                onBack = {
                    when {
                        uiState.sessionPhotos.isEmpty() -> onFinished()

                        viewModel.isAttachedToLoad && uiState.sessionPhotos.all { it.savedToDb } -> {
                            viewModel.finishSession()
                            onFinished()
                        }

                        else -> viewModel.openBatchReview()
                    }
                },
                viewModel = viewModel,
            )
        }
    }
}
