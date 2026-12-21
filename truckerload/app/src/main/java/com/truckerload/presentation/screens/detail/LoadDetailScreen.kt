package com.truckerload.presentation.screens.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.model.withRouteMetrics
import com.truckerload.presentation.components.DashboardHero
import com.truckerload.presentation.components.LoadDetailSkeleton
import com.truckerload.presentation.components.OriginAnchoredMenu
import com.truckerload.presentation.components.ScreenLoadError
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.screens.privacy.PrivacyTrustBadge
import com.truckerload.presentation.theme.BentoGlassTheme
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.UiDimens
import com.truckerload.presentation.theme.focusAfterNavigate
import com.truckerload.presentation.utils.TabletCenteredContent
import com.truckerload.presentation.utils.TabletDetailMaxWidth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoadDetailScreen(
    loadId: String,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onEditMiles: () -> Unit = onEdit,
    onEditFinish: () -> Unit,
    onDelete: () -> Unit,
    onPhotoClick: (String) -> Unit = {},
    onScanClick: (String) -> Unit = {},
    onCamera: (loadId: String, tripId: String, loadDate: String) -> Unit = { _, _, _ -> },
    onScanner: (loadId: String, tripId: String, loadDate: String) -> Unit = { _, _, _ -> },
    onOpenPrivacy: () -> Unit = {},
    showBack: Boolean = true,
) {
    val viewModel: LoadDetailViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val linkedPhotos by viewModel.linkedPhotos.collectAsStateWithLifecycle()
    val linkedScans by viewModel.linkedScans.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val deliveredMessage = stringResource(R.string.load_detail_marked_delivered)
    val deleteFailed = stringResource(R.string.load_delete_failed)
    val saveErrorEmpty = stringResource(R.string.common_save_error, "")
    val importDone = stringResource(R.string.load_detail_import_done)
    val importFailed = stringResource(R.string.load_detail_import_failed)
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var showCancelDialog by rememberSaveable { mutableStateOf(false) }
    var cancelDialogAt by rememberSaveable { mutableStateOf(0L) }
    var showRestoreConfirm by rememberSaveable { mutableStateOf(false) }
    val cancelDone = stringResource(R.string.load_cancel_done)
    val restoreDone = stringResource(R.string.load_cancel_restored)
    val onDeleteState by rememberUpdatedState(onDelete)
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                LoadDetailEvent.Deleted -> onDeleteState()
                is LoadDetailEvent.Message -> snackbarHostState.showSnackbar(event.text)
            }
        }
    }

    Scaffold(
        containerColor = BentoGlassTheme.ScreenBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            val trip = uiState.load?.tripId?.takeIf { it.isNotBlank() }
            DashboardHero(
                title = stringResource(R.string.load_detail_title),
                subtitle = trip?.let { stringResource(R.string.load_detail_trip_line, it) },
                showBack = showBack,
                onBack = onBack,
                modifier = Modifier.focusAfterNavigate(
                    key = loadId,
                    enabled = !uiState.isLoading && uiState.load != null,
                ),
                actions = {
                    if (uiState.load != null) {
                        val onHero = LocalBrandPalette.current.heroText
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.size(UiDimens.ToolbarTouchTarget),
                        ) {
                            Icon(
                                AppIcons.Edit,
                                contentDescription = stringResource(R.string.common_edit),
                                tint = onHero,
                            )
                        }
                        LoadDetailOverflowMenu(onDelete = { showDeleteConfirm = true })
                    }
                },
            ) {
                PrivacyTrustBadge(
                    onClick = onOpenPrivacy,
                    modifier = Modifier.padding(start = 16.dp, top = 8.dp),
                )
            }
        },
    ) { padding ->
        TabletCenteredContent(maxWidth = TabletDetailMaxWidth) {
            when {
                uiState.loadError != null -> ScreenLoadError(
                    onRetry = viewModel::refresh,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                )

                uiState.isLoading || uiState.load == null -> LoadDetailSkeleton(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                )

                else -> {
                    uiState.load?.let { raw ->
                        val l = remember(raw) { raw.withRouteMetrics() }
                        LoadDetailLoadedContent(
                            load = l,
                            photos = linkedPhotos,
                            scans = linkedScans,
                            onEditMiles = onEditMiles,
                            onEditFinish = {
                                if (l.actualFinishDate.isNullOrBlank()) {
                                    viewModel.completeNow(deliveredMessage, saveErrorEmpty)
                                } else {
                                    onEditFinish()
                                }
                            },
                            onSaveDeadhead = { miles -> viewModel.setDeadheadMiles(miles, saveErrorEmpty) },
                            onDisputeChanged = { updated -> viewModel.updateDispute(updated, saveErrorEmpty) },
                            onPhotoClick = onPhotoClick,
                            onCamera = { onCamera(l.id, l.tripId, l.date) },
                            onScanner = { onScanner(l.id, l.tripId, l.date) },
                            onScanClick = { scan -> onScanClick(scan.id) },
                            onImportFile = { uri, mime ->
                                viewModel.importDocument(uri, mime, importDone, importFailed)
                            },
                            onCancelLoad = {
                                cancelDialogAt = System.currentTimeMillis()
                                showCancelDialog = true
                            },
                            onRestoreLoad = { showRestoreConfirm = true },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(padding)
                                .imePadding(),
                        )
                    }
                }
            }
        }
    }
    val dialogLoad = uiState.load
    if (showCancelDialog && dialogLoad != null) {
        LoadCancelDialog(
            load = dialogLoad,
            nowMillis = cancelDialogAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
            onDismiss = { showCancelDialog = false },
            onConfirm = { tonu ->
                showCancelDialog = false
                viewModel.cancelLoad(tonu, cancelDone, saveErrorEmpty)
            },
        )
    }
    if (showRestoreConfirm && dialogLoad != null) {
        LoadRestoreDialog(
            load = dialogLoad,
            onDismiss = { showRestoreConfirm = false },
            onConfirm = {
                showRestoreConfirm = false
                viewModel.undoCancel(restoreDone, saveErrorEmpty)
            },
        )
    }
    if (showDeleteConfirm && dialogLoad != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.load_delete_confirm_title)) },
            text = { Text(stringResource(R.string.load_delete_confirm_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    viewModel.delete(deleteFailed)
                }) {
                    Text(
                        stringResource(R.string.common_delete),
                        color = LocalTruckColors.current.Danger,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun LoadDetailOverflowMenu(onDelete: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val danger = LocalTruckColors.current.Danger
    val onHero = LocalBrandPalette.current.heroText
    Box {
        IconButton(
            onClick = { open = true },
            modifier = Modifier.size(UiDimens.ToolbarTouchTarget),
        ) {
            Icon(
                AppIcons.MoreVert,
                contentDescription = stringResource(R.string.load_detail_p0_more_actions),
                tint = onHero,
            )
        }
        OriginAnchoredMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = BentoGlassTheme.ScreenBackground,
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(R.string.common_delete),
                        color = danger,
                    )
                },
                leadingIcon = {
                    Icon(
                        AppIcons.Delete,
                        contentDescription = null,
                        tint = danger,
                    )
                },
                onClick = {
                    open = false
                    onDelete()
                },
            )
        }
    }
}
