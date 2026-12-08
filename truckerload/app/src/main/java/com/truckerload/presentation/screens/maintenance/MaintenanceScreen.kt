package com.truckerload.presentation.screens.maintenance

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.share.ShareImportDestination
import com.truckerload.presentation.components.SoftAppPageScaffold
import com.truckerload.presentation.components.verticalContentScroll
import com.truckerload.share.ShareHandoffEffect
import com.truckerload.share.contentUri

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaintenanceScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val viewModel: MaintenanceViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    ShareHandoffEffect(ShareImportDestination.MAINTENANCE) { files ->
        val uri = files.firstOrNull()?.contentUri(context) ?: return@ShareHandoffEffect
        viewModel.processReceiptPhoto(uri)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success ->
        viewModel.onCameraResult(success)
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            viewModel.processReceiptPhoto(uri)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            takePictureLauncher.launch(viewModel.prepareCameraCapture())
        }
    }

    fun launchCamera() {
        viewModel.dismissReceiptSourcePicker()
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            takePictureLauncher.launch(viewModel.prepareCameraCapture())
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun launchGallery() {
        viewModel.dismissReceiptSourcePicker()
        galleryLauncher.launch("image/*")
    }

    val dialogOwnsError = uiState.showAddTask || uiState.showAddArchive || uiState.pendingDone != null
    val screenError = uiState.errorMessage?.takeUnless { dialogOwnsError }?.let { errorText(it) }
    LaunchedEffect(screenError) {
        if (screenError != null) {
            snackbarHostState.showSnackbar(screenError)
            viewModel.consumeError()
        }
    }

    SoftAppPageScaffold(
        title = stringResource(R.string.maintenance_title),
        useDashboardHero = true,
        showBack = true,
        onBack = onBack,
        showPhoneMenu = false,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalContentScroll()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MaintenanceReminderHost(taskSaved = viewModel.taskSaved)
            MaintenanceTasksSection(
                activeProgress = uiState.activeProgress,
                completedTasks = uiState.completedTasks,
                onAddTask = viewModel::openAddTask,
                onCompleteTask = viewModel::requestComplete,
                onDeleteTask = viewModel::requestDeleteTask,
                onEditTask = viewModel::openEditTask,
            )
            MaintenanceArchiveSection(
                archive = uiState.archive,
                isProcessingPhoto = uiState.isProcessingPhoto,
                onAddArchive = viewModel::openAddArchive,
                onDeleteVisit = viewModel::requestDeleteVisit,
                onOpenPhoto = viewModel::openReceiptViewer,
                onEditVisit = viewModel::openEditVisit,
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (uiState.showReceiptSourcePicker) {
        ReceiptSourceDialog(
            onDismiss = viewModel::dismissReceiptSourcePicker,
            onCamera = { launchCamera() },
            onGallery = { launchGallery() },
        )
    }

    if (uiState.showAddTask) {
        AddTaskDialog(
            draft = uiState.taskDraft,
            isSaving = uiState.isSaving,
            errorKey = uiState.errorMessage,
            onDismiss = viewModel::dismissAddTask,
            onChange = viewModel::updateTaskDraft,
            onSave = viewModel::saveTask,
        )
    }

    if (uiState.showAddArchive) {
        AddArchiveDialog(
            draft = uiState.archiveDraft,
            isSaving = uiState.isSaving,
            isProcessingPhoto = uiState.isProcessingPhoto,
            errorKey = uiState.errorMessage,
            onDismiss = viewModel::dismissAddArchive,
            onChange = viewModel::updateArchiveDraft,
            onSave = viewModel::saveArchive,
            onScanPhoto = viewModel::openReceiptSourcePicker,
        )
    }

    uiState.viewingReceiptPath?.let { path ->
        ReceiptPhotoViewerDialog(
            path = path,
            onDismiss = viewModel::dismissReceiptViewer,
        )
    }

    uiState.pendingDone?.let { pending ->
        MaintenanceDoneDialog(
            pending = pending,
            isSaving = uiState.isSaving,
            errorKey = uiState.errorMessage,
            onOdometerChange = viewModel::updatePendingOdometer,
            onDone = { viewModel.confirmComplete(logVisit = false) },
            onLogVisit = { viewModel.confirmComplete(logVisit = true) },
            onDismiss = viewModel::dismissPendingDone,
        )
    }

    uiState.pendingDelete?.let { pending ->
        MaintenanceDeleteConfirm(
            pending = pending,
            onConfirm = viewModel::confirmPendingDelete,
            onDismiss = viewModel::dismissPendingDelete,
        )
    }
}
