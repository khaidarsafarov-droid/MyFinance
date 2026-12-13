package com.truckerload.presentation.screens.gallery

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.presentation.ScreenPhase
import com.truckerload.presentation.components.EmptyState
import com.truckerload.presentation.components.ScreenLoadError
import com.truckerload.presentation.components.ScreenLoading
import com.truckerload.presentation.components.SoftAppPageScaffold
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.LocalBrandPalette
import kotlinx.coroutines.launch
import com.truckerload.presentation.components.TlTextButton as TextButton

@Suppress("LongMethod", "MaxLineLength")
@Composable
fun GalleryLoadScreen(
    onBack: () -> Unit,
    onOpenItem: (String) -> Unit,
    viewModel: GalleryMediaViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var selecting by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    var confirmDelete by remember { mutableStateOf(false) }
    var newestFirst by rememberSaveable { mutableStateOf(true) }
    var movePicker by remember { mutableStateOf(false) }
    val shown = remember(state.items, newestFirst) { GalleryCatalog.sorted(state.items, newestFirst) }
    LaunchedEffect(state.items) {
        val ids = state.items.mapTo(HashSet()) { it.id }
        val dropped = selected.removeAll { it !in ids }
        if (dropped && selected.isEmpty()) selecting = false
    }
    fun clearSelection() {
        selecting = false
        selected.clear()
    }
    BackHandler(enabled = selecting) { clearSelection() }
    val unlinked = stringResource(R.string.filter_unlinked)
    val title = when {
        selecting -> stringResource(R.string.gallery_selected, selected.size)
        state.unlinked || state.title.isBlank() -> unlinked
        else -> state.title
    }
    val shareFailed = stringResource(R.string.gallery_share_failed)
    val movedMessage = stringResource(R.string.gallery_moved)
    Box(modifier = Modifier.fillMaxSize()) {
        GalleryLoadGridContent(
            title = title,
            route = if (selecting) "" else state.route,
            kind = state.kind,
            items = shown,
            phase = state.phase,
            selecting = selecting,
            selectedIds = selected.toSet(),
            onBack = {
                if (selecting) {
                    clearSelection()
                } else {
                    onBack()
                }
            },
            onRetry = viewModel::retry,
            onStartSelect = {
                selecting = true
            },
            onToggle = { id ->
                if (!selecting) {
                    selecting = true
                }
                if (id in selected) selected.remove(id) else selected.add(id)
            },
            onOpen = onOpenItem,
            onShare = {
                val paths = state.items.filter { it.id in selected }.map { it.filePath }
                val ok = shareGalleryFiles(context, state.kind, paths)
                if (!ok) {
                    scope.launch { snackbarHostState.showSnackbar(shareFailed) }
                }
            },
            onDelete = { confirmDelete = true },
            onSelectAll = {
                selected.clear()
                selected.addAll(state.items.map { it.id })
            },
            onMove = { movePicker = true },
            newestFirst = newestFirst,
            onToggleSort = { newestFirst = !newestFirst },
        )
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
    if (movePicker) {
        val move: (String?) -> Unit = { target ->
            movePicker = false
            viewModel.move(selected.toList(), state.kind, target)
            clearSelection()
            scope.launch { snackbarHostState.showSnackbar(movedMessage) }
        }
        GalleryLoadPickerSheet(
            title = stringResource(R.string.gallery_move_to_load),
            kind = state.kind,
            items = state.allMedia,
            loads = state.loads,
            onlyWithMedia = false,
            onPick = { move(it) },
            onDismiss = { movePicker = false },
            onUnlink = if (state.unlinked) null else ({ move(null) }),
            excludeKey = state.loadKey,
        )
    }
    if (confirmDelete) {
        val count = selected.size
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.gallery_delete_selected_title)) },
            text = {
                Text(
                    pluralStringResource(R.plurals.gallery_delete_selected_message, count, count),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        viewModel.delete(selected.toList(), state.kind)
                        clearSelection()
                    },
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Suppress("LongMethod")
@Composable
internal fun GalleryLoadGridContent(
    title: String,
    route: String,
    kind: GalleryKind,
    items: List<GalleryMediaRef>,
    phase: ScreenPhase,
    selecting: Boolean,
    selectedIds: Set<String>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onStartSelect: () -> Unit,
    onToggle: (String) -> Unit,
    onOpen: (String) -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onSelectAll: () -> Unit = {},
    onMove: () -> Unit = {},
    newestFirst: Boolean = true,
    onToggleSort: () -> Unit = {},
) {
    val brand = LocalBrandPalette.current
    SoftAppPageScaffold(
        title = title,
        subtitle = route.ifBlank { null },
        useDashboardHero = true,
        showBack = true,
        onBack = onBack,
        showPhoneMenu = false,
        actions = {
            if (selecting && selectedIds.size < items.size) {
                TextButton(onClick = onSelectAll) {
                    Text(stringResource(R.string.gallery_select_all), color = brand.heroText)
                }
            } else if (!selecting && items.isNotEmpty()) {
                IconButton(onClick = onStartSelect) {
                    Icon(
                        AppIcons.CheckCircle,
                        contentDescription = stringResource(R.string.gallery_select),
                        tint = brand.heroText,
                    )
                }
            }
        },
    ) { padding ->
        if (phase == ScreenPhase.Content && selecting) {
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                GalleryGrid(
                    kind = kind,
                    items = items,
                    selecting = true,
                    selectedIds = selectedIds,
                    onToggle = onToggle,
                    onOpen = onOpen,
                    modifier = Modifier.weight(1f),
                )
                GallerySelectionBar(
                    enabled = selectedIds.isNotEmpty(),
                    onShare = onShare,
                    onMove = onMove,
                    onDelete = onDelete,
                )
            }
            return@SoftAppPageScaffold
        }
        when (phase) {
            ScreenPhase.Loading -> ScreenLoading(modifier = Modifier.padding(padding))

            ScreenPhase.Error -> ScreenLoadError(onRetry = onRetry, modifier = Modifier.padding(padding))

            ScreenPhase.Empty -> EmptyState(
                icon = if (kind == GalleryKind.PHOTOS) AppIcons.PhotoLibrary else AppIcons.DocumentScanner,
                title = stringResource(
                    if (kind == GalleryKind.PHOTOS) R.string.gallery_empty_photos else R.string.gallery_empty_scans,
                ),
                message = stringResource(R.string.gallery_empty_filter),
                modifier = Modifier.padding(padding),
            )

            ScreenPhase.Content -> Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                GallerySortPill(newestFirst = newestFirst, onToggle = onToggleSort)
                GalleryGrid(
                    kind = kind,
                    items = items,
                    selecting = false,
                    selectedIds = selectedIds,
                    onToggle = onToggle,
                    onOpen = onOpen,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
