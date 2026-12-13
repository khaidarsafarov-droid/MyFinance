package com.truckerload.presentation.screens.gallery

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.model.ScanDocumentCategory
import com.truckerload.domain.share.ShareImportDestination
import com.truckerload.presentation.ScreenPhase
import com.truckerload.presentation.components.EmptyState
import com.truckerload.presentation.components.EmptyStateButton
import com.truckerload.presentation.components.EmptyStateSecondaryButton
import com.truckerload.presentation.components.ScreenLoadError
import com.truckerload.presentation.components.ScreenLoading
import com.truckerload.presentation.components.SoftAppPageScaffold
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.screens.scanner.labelRes
import com.truckerload.presentation.theme.AppFilterChip
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.BentoGlassClickableCard
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.appFormField
import com.truckerload.share.ShareHandoffEffect
import com.truckerload.share.ShareKeptFile
import com.truckerload.share.contentUri
import com.truckerload.utils.MediaStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar

private val LOAD_CARD_MIN_WIDTH = 340.dp

@Suppress("LongMethod")
@Composable
fun GalleryScreen(
    initialTab: GalleryKind,
    onBack: () -> Unit,
    onOpenLoad: (GalleryKind, String) -> Unit,
    onTakePhoto: () -> Unit,
    onScan: () -> Unit,
    viewModel: GalleryViewModel = hiltViewModel(),
) {
    viewModel.ensureInitialTab(initialTab)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    GalleryShareEffects(context, viewModel)
    LaunchedEffect(Unit) {
        val scansDir = withContext(Dispatchers.IO) { MediaStorage.scansDir(context) }
        viewModel.cleanupOrphanScanFiles(scansDir)
    }
    val unlinked = stringResource(R.string.filter_unlinked)
    val locale = LocalConfiguration.current.locales[0]
    val categoryLabels = ScanDocumentCategory.entries.associate { category ->
        category.name to stringResource(category.labelRes())
    }
    val cards = remember(
        uiState.items,
        uiState.loads,
        uiState.filter,
        uiState.query,
        unlinked,
        locale,
        categoryLabels,
    ) {
        GalleryCatalog.buildCards(
            items = uiState.items,
            loads = uiState.loads,
            filter = uiState.filter,
            query = uiState.query,
            now = Calendar.getInstance(),
            unlinkedLabel = unlinked,
            locale = locale,
            categoryLabels = categoryLabels,
        )
    }
    val tab = if (uiState.phase == ScreenPhase.Loading) initialTab else uiState.tab
    var byLoadSheet by rememberSaveable { mutableStateOf(false) }
    val allFiles = remember(uiState.photos, uiState.scans) { uiState.photos + uiState.scans }
    val storageLine = rememberGalleryStorageLine(allFiles)
    var cleanupSheet by rememberSaveable { mutableStateOf(false) }
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        viewModel.importFiles(context, GalleryKind.PHOTOS, uris)
    }
    val pickScans = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        viewModel.importFiles(context, GalleryKind.SCANS, uris)
    }
    val phase = when (uiState.phase) {
        ScreenPhase.Loading, ScreenPhase.Error -> uiState.phase
        else -> if (cards.isEmpty()) ScreenPhase.Empty else ScreenPhase.Content
    }
    GalleryScreenContent(
        tab = tab,
        filter = uiState.filter,
        query = uiState.query,
        cards = cards,
        phase = phase,
        filteredEmpty = uiState.items.isNotEmpty() && cards.isEmpty(),
        onBack = onBack,
        onTab = viewModel::setTab,
        onFilter = { filter ->
            viewModel.setFilter(filter)
            if (filter == GalleryFilter.BY_LOAD) byLoadSheet = true
        },
        onQuery = viewModel::setQuery,
        onRetry = viewModel::retry,
        onOpenLoad = { onOpenLoad(tab, it) },
        onCapture = if (tab == GalleryKind.PHOTOS) onTakePhoto else onScan,
        photoCount = uiState.photoCount,
        scanCount = uiState.scanCount,
        storageLine = storageLine,
        onCleanUp = { cleanupSheet = true },
        onCaptureOther = if (tab == GalleryKind.PHOTOS) onScan else onTakePhoto,
        onImport = {
            if (tab == GalleryKind.PHOTOS) {
                pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } else {
                pickScans.launch(arrayOf("application/pdf", "image/*"))
            }
        },
    )
    if (cleanupSheet) {
        GalleryCleanupSheet(
            photos = uiState.photos,
            scans = uiState.scans,
            onDelete = viewModel::deleteFiles,
            onDismiss = { cleanupSheet = false },
        )
    }
    if (byLoadSheet) {
        GalleryLoadPickerSheet(
            title = stringResource(R.string.filter_by_load),
            kind = tab,
            items = uiState.items,
            loads = uiState.loads,
            onlyWithMedia = true,
            onPick = { key ->
                byLoadSheet = false
                onOpenLoad(tab, key)
            },
            onDismiss = { byLoadSheet = false },
        )
    }
}

@Suppress("LongMethod")
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun GalleryScreenContent(
    tab: GalleryKind,
    filter: GalleryFilter,
    query: String,
    cards: List<GalleryLoadCard>,
    phase: ScreenPhase,
    filteredEmpty: Boolean,
    onBack: () -> Unit,
    onTab: (GalleryKind) -> Unit,
    onFilter: (GalleryFilter) -> Unit,
    onQuery: (String) -> Unit,
    onRetry: () -> Unit,
    onOpenLoad: (String) -> Unit,
    onCapture: () -> Unit,
    photoCount: Int? = null,
    scanCount: Int? = null,
    storageLine: String? = null,
    onCleanUp: () -> Unit = {},
    onCaptureOther: (() -> Unit)? = null,
    onImport: (() -> Unit)? = null,
) {
    SoftAppPageScaffold(
        title = stringResource(R.string.drawer_documents),
        useDashboardHero = true,
        showBack = true,
        onBack = onBack,
        showPhoneMenu = false,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            GalleryTabRow(tab = tab, onTab = onTab, photoCount = photoCount, scanCount = scanCount)
            GalleryFilterRow(filter = filter, onFilter = onFilter)
            GallerySearchField(
                value = query,
                onValueChange = onQuery,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            if (!storageLine.isNullOrBlank() && phase == ScreenPhase.Content) {
                GalleryStorageBar(line = storageLine, onCleanUp = onCleanUp)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when (phase) {
                    ScreenPhase.Loading -> ScreenLoading(modifier = Modifier.padding(horizontal = 16.dp))

                    ScreenPhase.Error -> ScreenLoadError(onRetry = onRetry)

                    ScreenPhase.Empty -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        EmptyState(
                            icon = if (tab == GalleryKind.PHOTOS) AppIcons.PhotoLibrary else AppIcons.DocumentScanner,
                            title = stringResource(
                                when {
                                    filteredEmpty -> R.string.gallery_empty_filter_title
                                    tab == GalleryKind.PHOTOS -> R.string.gallery_empty_photos
                                    else -> R.string.gallery_empty_scans
                                },
                            ),
                            message = stringResource(
                                when {
                                    filteredEmpty -> R.string.gallery_empty_filter_body
                                    else -> R.string.gallery_empty_message
                                },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            primaryAction = {
                                if (filteredEmpty) {
                                    EmptyStateButton(
                                        label = stringResource(R.string.gallery_clear_search_filter),
                                        onClick = {
                                            onQuery("")
                                            onFilter(GalleryFilter.ALL)
                                        },
                                    )
                                } else {
                                    EmptyStateButton(
                                        label = stringResource(
                                            if (tab == GalleryKind.PHOTOS) {
                                                R.string.empty_take_photo
                                            } else {
                                                R.string.gallery_action_scan
                                            },
                                        ),
                                        onClick = onCapture,
                                        icon = if (tab == GalleryKind.PHOTOS) {
                                            AppIcons.PhotoCamera
                                        } else {
                                            AppIcons.DocumentScanner
                                        },
                                    )
                                }
                            },
                            secondaryAction = {
                                if (!filteredEmpty && onCaptureOther != null) {
                                    EmptyStateSecondaryButton(
                                        label = stringResource(
                                            if (tab == GalleryKind.PHOTOS) {
                                                R.string.gallery_action_scan
                                            } else {
                                                R.string.empty_take_photo
                                            },
                                        ),
                                        onClick = onCaptureOther,
                                        icon = if (tab == GalleryKind.PHOTOS) {
                                            AppIcons.DocumentScanner
                                        } else {
                                            AppIcons.PhotoCamera
                                        },
                                    )
                                }
                            },
                            tertiaryAction = {
                                if (!filteredEmpty && onImport != null) {
                                    EmptyStateSecondaryButton(
                                        label = stringResource(R.string.gallery_import),
                                        onClick = onImport,
                                        icon = AppIcons.PhotoLibrary,
                                    )
                                }
                            },
                        )
                    }

                    ScreenPhase.Content -> LazyVerticalGrid(
                        columns = GridCells.Adaptive(LOAD_CARD_MIN_WIDTH),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(cards, key = { it.loadKey }, contentType = { "gallery-load" }) { card ->
                            GalleryLoadCardRow(
                                card = card,
                                kind = tab,
                                onClick = { onOpenLoad(card.loadKey) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryTabRow(tab: GalleryKind, onTab: (GalleryKind) -> Unit, photoCount: Int?, scanCount: Int?) {
    val brand = LocalBrandPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GalleryKind.entries.forEach { kind ->
            val selected = kind == tab
            val name = stringResource(
                if (kind == GalleryKind.PHOTOS) R.string.gallery_tab_photos else R.string.gallery_tab_scans,
            )
            val count = if (kind == GalleryKind.PHOTOS) photoCount else scanCount
            val label = if (count != null) "$name ($count)" else name
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onTab(kind) }),
                shape = RoundedCornerShape(50),
                color = if (selected) brand.primary else brand.card,
                contentColor = if (selected) brand.onPrimary else brand.textPrimary,
                border = BorderStroke(1.dp, if (selected) brand.primary else brand.cardBorder),
            ) {
                Text(
                    text = label,
                    color = if (selected) brand.onPrimary else brand.textPrimary,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun GalleryFilterRow(filter: GalleryFilter, onFilter: (GalleryFilter) -> Unit) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        GalleryFilter.entries.forEach { item ->
            AppFilterChip(
                selected = filter == item,
                onClick = { onFilter(item) },
                label = {
                    Text(
                        stringResource(
                            when (item) {
                                GalleryFilter.ALL -> R.string.filter_all
                                GalleryFilter.TODAY -> R.string.filter_today
                                GalleryFilter.THIS_WEEK -> R.string.filter_this_week
                                GalleryFilter.BY_LOAD -> R.string.filter_by_load
                            },
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun GallerySearchField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .appFormField(),
        placeholder = {
            Text(
                text = stringResource(R.string.gallery_search_hint),
                color = AppTextFieldDefaults.hintColor(),
            )
        },
        leadingIcon = {
            Icon(
                AppIcons.Search,
                contentDescription = stringResource(R.string.common_search),
                tint = AppTextFieldDefaults.iconColor(),
            )
        },
        trailingIcon = if (value.isEmpty()) {
            null
        } else {
            {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(
                        AppIcons.Close,
                        contentDescription = stringResource(R.string.gallery_clear_search),
                        tint = AppTextFieldDefaults.iconColor(),
                    )
                }
            }
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = AppTextFieldDefaults.inputColor(),
        ),
        colors = AppTextFieldDefaults.outlined(),
    )
}

@Suppress("LongMethod")
@Composable
private fun GalleryLoadCardRow(card: GalleryLoadCard, kind: GalleryKind, onClick: () -> Unit) {
    val tc = LocalTruckColors.current
    val count = pluralStringResource(
        if (kind == GalleryKind.PHOTOS) R.plurals.gallery_photo_count else R.plurals.gallery_scan_count,
        card.count,
        card.count,
    )
    BentoGlassClickableCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = card.tripId,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = tc.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (card.loadKey == GalleryCatalog.UNLINKED) {
                Text(
                    text = stringResource(R.string.gallery_unlinked_hint),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tc.AccentPrimary,
                )
            }
            if (card.route.isNotBlank()) {
                Text(
                    text = card.route,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tc.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = card.dateLabel, style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary)
                Text(text = count, style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary)
            }
            if (card.thumbnailPaths.isNotEmpty()) {
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    card.thumbnailPaths.forEach { path ->
                        GalleryThumb(
                            path = path,
                            kind = kind,
                            maxEdgePx = 192,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun GalleryThumb(path: String, kind: GalleryKind, maxEdgePx: Int, contentDescription: String?, modifier: Modifier = Modifier) {
    val tc = LocalTruckColors.current
    val bitmap = rememberGalleryThumbnail(path, maxEdgePx)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = if (kind == GalleryKind.PHOTOS) AppIcons.PhotoCamera else AppIcons.DocumentScanner,
                contentDescription = contentDescription,
                tint = tc.TextSecondary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun GalleryShareEffects(context: Context, viewModel: GalleryViewModel) {
    ShareHandoffEffect(ShareImportDestination.GALLERY_TRUCK) { files ->
        storeSharedPaper(context, viewModel, files, ScanDocumentCategory.TRUCK)
    }
    ShareHandoffEffect(ShareImportDestination.GALLERY_OTHER) { files ->
        storeSharedPaper(context, viewModel, files, ScanDocumentCategory.OTHER)
    }
}

private suspend fun storeSharedPaper(
    context: Context,
    viewModel: GalleryViewModel,
    files: List<ShareKeptFile>,
    category: ScanDocumentCategory,
) {
    val file = files.firstOrNull() ?: return
    val source = file.contentUri(context) ?: return
    val stored = withContext(Dispatchers.IO) {
        val dest = File(MediaStorage.scansDir(context), "share_${System.currentTimeMillis()}_${file.displayName}")
        context.contentResolver.openInputStream(source)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        }
        dest.takeIf { it.isFile && it.length() > 0L }
    }
    if (stored != null) viewModel.storeSharedScan(stored, file.displayName, category)
}
