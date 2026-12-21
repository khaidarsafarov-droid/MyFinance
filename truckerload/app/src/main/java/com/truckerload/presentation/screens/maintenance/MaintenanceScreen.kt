package com.truckerload.presentation.screens.maintenance

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.ingest.MaintenanceScanSeed
import com.truckerload.domain.maintenance.MaintenanceVisits
import com.truckerload.domain.share.ShareImportDestination
import com.truckerload.domain.share.SharedFileFormat
import com.truckerload.presentation.components.CameraPermissionDeniedPanel
import com.truckerload.presentation.components.SoftAppPageScaffold
import com.truckerload.presentation.components.verticalContentScroll
import com.truckerload.presentation.motion.rememberEntranceWindow
import com.truckerload.presentation.motion.staggeredEntrance
import com.truckerload.share.ShareHandoffEffect
import com.truckerload.share.SmartImportBanner
import com.truckerload.share.contentUri
import com.truckerload.utils.MaintenancePhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaintenanceScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val viewModel: MaintenanceViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // A photo shared to Maintenance is only stored: it opens a new visit with the picture attached.
    ShareHandoffEffect(ShareImportDestination.MAINTENANCE) { files ->
        // A scanned shop invoice (PDF with recognized text) opens a prefilled repair visit instead.
        val scanned = files.singleOrNull()?.takeIf { it.format == SharedFileFormat.PDF && it.text.isNotBlank() }
        if (scanned != null) {
            val seed = withContext(Dispatchers.Default) { MaintenanceScanSeed.from(scanned.text) }
            viewModel.openNewVisitFromScan(seed, scanned.displayName)
            return@ShareHandoffEffect
        }
        val uris = files.mapNotNull { it.contentUri(context) }
        if (uris.isEmpty()) return@ShareHandoffEffect
        viewModel.attachSharedPhotos(uris)
    }

    // "Done" tapped on a reminder notification opens this screen with the service sheet.
    val doneRequest by MaintenanceDoneRequests.requests.collectAsStateWithLifecycle()
    LaunchedEffect(doneRequest) { doneRequest?.let(viewModel::openDone) }
    val quickTitles = QuickReminder.entries.associateWith { quickTitle(it) }

    var pendingCameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success ->
        val path = pendingCameraPath
        pendingCameraPath = null
        if (path != null) viewModel.attachCapturedPhoto(File(path), success)
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents(),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.attachPickedPhotos(uris) else viewModel.dismissPhotoSource()
    }

    fun startCamera() {
        val file = MaintenancePhotoStore.createCameraCaptureFile(context)
        pendingCameraPath = file.absolutePath
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        takePictureLauncher.launch(uri)
    }

    var cameraDenied by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            cameraDenied = false
            startCamera()
        } else {
            cameraDenied = true
        }
    }

    fun launchCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) startCamera() else permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    fun launchGallery() {
        galleryLauncher.launch("image/*")
    }

    SoftAppPageScaffold(
        title = stringResource(R.string.maintenance_title),
        useDashboardHero = true,
        showBack = true,
        onBack = onBack,
        showPhoneMenu = false,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalContentScroll()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SmartImportBanner()
            if (cameraDenied) {
                CameraPermissionDeniedPanel(
                    onContinueWithoutPhoto = { cameraDenied = false },
                    onOpenLibrary = {
                        cameraDenied = false
                        galleryLauncher.launch("image/*")
                    },
                )
            }
            MaintenanceReminderHost(taskSaved = viewModel.taskSaved)
            val playEntrance = rememberEntranceWindow()
            Box(Modifier.staggeredEntrance(0, playEntrance)) {
                MaintenanceSummaryRow(
                    activeProgress = uiState.activeProgress,
                    archive = uiState.archive,
                    photos = uiState.visitPhotos,
                    onUpdateOdometer = viewModel::openOdometer,
                )
            }
            Box(Modifier.staggeredEntrance(1, playEntrance)) {
                MaintenanceTasksSection(
                    activeProgress = uiState.activeProgress,
                    onAddTask = { viewModel.openAddTask() },
                    onQuickAdd = { quick -> viewModel.openAddTask(quick, quickTitles.getValue(quick)) },
                    onCompleteTask = viewModel::openDone,
                    onEditTask = viewModel::openEditTask,
                    onSnoozeTask = viewModel::snoozeTask,
                    onDeleteTask = viewModel::requestDeleteTask,
                )
            }
            Box(Modifier.staggeredEntrance(2, playEntrance)) {
                MaintenanceArchiveSection(
                    archive = uiState.archive,
                    photos = uiState.visitPhotos,
                    filter = uiState.historyFilter,
                    onFilter = viewModel::setHistoryFilter,
                    onAddArchive = viewModel::openAddArchive,
                    onOpenVisit = viewModel::openVisitDetail,
                    onEditVisit = viewModel::openEditVisit,
                    onDeleteVisit = viewModel::requestDeleteVisit,
                )
            }
            if (uiState.photoFailed) {
                Text(
                    text = stringResource(R.string.maintenance_photo_failed),
                    color = com.truckerload.presentation.theme.LocalTruckColors.current.AccentExpense,
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (uiState.showPhotoSource) {
        PhotoSourceDialog(
            onDismiss = viewModel::dismissPhotoSource,
            onCamera = { launchCamera() },
            onGallery = { launchGallery() },
        )
    }

    MaintenanceSheets(uiState = uiState, viewModel = viewModel)

    uiState.viewer?.let { viewer ->
        val photos = remember(uiState.archive, uiState.visitPhotos, viewer.visitCreatedAt) {
            MaintenanceVisits.group(uiState.archive, uiState.visitPhotos)
                .filter { it.createdAt == viewer.visitCreatedAt }
                .flatMap { it.photos }
        }
        if (photos.isEmpty()) {
            LaunchedEffect(Unit) { viewModel.dismissPhotoViewer() }
        } else {
            MaintenancePhotoViewer(
                photos = photos,
                startPath = viewer.startPath,
                onDelete = viewModel::requestDeletePhoto,
                onDismiss = viewModel::dismissPhotoViewer,
            )
        }
    }

    uiState.pendingDelete?.let { pending ->
        MaintenanceDeleteConfirm(
            pending = pending,
            onConfirm = viewModel::confirmPendingDelete,
            onDismiss = viewModel::dismissPendingDelete,
        )
    }
}

@Suppress("LongMethod")
@Composable
private fun MaintenanceSheets(uiState: MaintenanceUiState, viewModel: MaintenanceViewModel) {
    uiState.detailVisit?.let { createdAt ->
        val visits = remember(uiState.archive, uiState.visitPhotos) {
            MaintenanceVisits.group(uiState.archive, uiState.visitPhotos)
        }
        val visit = visits.firstOrNull { it.createdAt == createdAt }
        if (visit == null) {
            LaunchedEffect(createdAt) { viewModel.dismissVisitDetail() }
        } else {
            VisitDetailScreen(
                visit = visit,
                allVisits = visits,
                onDismiss = viewModel::dismissVisitDetail,
                onEdit = { viewModel.openEditVisit(visit.ids) },
                onDelete = { viewModel.requestDeleteVisit(visit.ids) },
                onAddPhoto = { viewModel.openPhotoSource(PhotoTarget.Visit(visit.createdAt)) },
                onOpenPhoto = { path -> viewModel.openPhotoViewer(visit.createdAt, path) },
            )
        }
    }
    if (uiState.showAddTask) {
        TaskSheet(
            draft = uiState.taskDraft,
            isSaving = uiState.isSaving,
            errorKey = uiState.errorMessage,
            onDismiss = viewModel::dismissAddTask,
            onChange = viewModel::updateTaskDraft,
            onSave = viewModel::saveTask,
        )
    }
    if (uiState.showAddArchive) {
        VisitSheet(
            draft = uiState.archiveDraft,
            isSaving = uiState.isSaving,
            errorKey = uiState.errorMessage,
            onDismiss = viewModel::dismissAddArchive,
            onChange = viewModel::updateArchiveDraft,
            onSave = viewModel::saveArchive,
            onAddPhoto = { viewModel.openPhotoSource(PhotoTarget.NewVisitForm) },
            onRemovePhoto = viewModel::removeDraftPhoto,
        )
    }
    uiState.doneDraft?.let { draft ->
        DoneSheet(
            draft = draft,
            isSaving = uiState.isSaving,
            errorKey = uiState.errorMessage,
            onDismiss = viewModel::dismissDone,
            onChange = viewModel::updateDoneDraft,
            onSave = viewModel::saveDone,
            onAddPhoto = { viewModel.openPhotoSource(PhotoTarget.DoneForm) },
            onRemovePhoto = viewModel::removeDraftPhoto,
        )
    }
    uiState.odometerDraft?.let { draft ->
        OdometerSheet(
            draft = draft,
            isSaving = uiState.isSaving,
            errorKey = uiState.errorMessage,
            onDismiss = viewModel::dismissOdometer,
            onChange = viewModel::updateOdometerDraft,
            onSave = viewModel::saveOdometer,
        )
    }
}
