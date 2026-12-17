package com.truckerload.presentation.screens.paycheck

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.paycheck.PaycheckPeriod
import com.truckerload.presentation.ScreenPhase
import com.truckerload.presentation.components.EmptyState
import com.truckerload.presentation.components.EmptyStateButton
import com.truckerload.presentation.components.EmptyStateSecondaryButton
import com.truckerload.presentation.components.ScreenLoadError
import com.truckerload.presentation.components.ScreenLoading
import com.truckerload.presentation.components.SoftActionChip
import com.truckerload.presentation.components.SoftAppPageScaffold
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.BrandPalettes
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalOledDarkEnabled
import com.truckerload.presentation.theme.LocalSemanticColors
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.SemanticColors
import com.truckerload.presentation.theme.Shapes
import com.truckerload.presentation.theme.SoftUiColors
import com.truckerload.presentation.theme.Typography
import com.truckerload.presentation.theme.forestDarkColorScheme
import com.truckerload.presentation.theme.overlayOledIfNeeded
import com.truckerload.presentation.theme.rememberHeldScreenPhase
import com.truckerload.presentation.theme.truckPaletteFrom
import com.truckerload.utils.PaycheckSourceFiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How long the "Deleted · Undo" snackbar waits before the delete is final (same on iOS). */
private const val UNDO_WINDOW_MS = 5_000L

/** Opens a stored paycheck file by path and display name. */
private typealias FileOpener = (path: String?, name: String?) -> Unit

@Composable
fun PaycheckJournalScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onAddForWeek: (weekNumber: Int, year: Int) -> Unit = { _, _ -> onAdd() },
) {
    PaycheckMidnightTheme {
        val context = LocalContext.current
        val viewModel: PaycheckJournalViewModel = hiltViewModel()
        val ui by viewModel.uiState.collectAsStateWithLifecycle()
        val snackbarHostState = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        val fileOpenFailed = stringResource(R.string.paycheck_file_open_failed)
        val exportFailed = stringResource(R.string.paycheck_export_failed)
        val showExportError: suspend (Boolean) -> Unit = { ok ->
            if (!ok) snackbarHostState.showSnackbar(exportFailed)
        }
        val openFile: FileOpener = { path, name ->
            if (!PaycheckSourceFiles.open(context, path, name)) {
                scope.launch { snackbarHostState.showSnackbar(fileOpenFailed) }
            }
        }
        UndoDeleteSnackbarEffect(viewModel, snackbarHostState)
        JournalSheets(ui, viewModel, openFile)

        val periodTitle = paycheckPeriodTitle(ui.selection)
        SoftAppPageScaffold(
            modifier = Modifier.fillMaxSize(),
            title = stringResource(R.string.paycheck_title),
            useDashboardHero = true,
            showBack = true,
            onBack = onBack,
            showPhoneMenu = false,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = { AddFab(onAdd) },
            actions = {
                SoftActionChip(
                    icon = AppIcons.Search,
                    contentDescription = stringResource(R.string.paycheck_search_action),
                    onClick = viewModel::toggleSearch,
                )
                ExportAction(
                    enabled = ui.rows.isNotEmpty(),
                    onCsv = { scope.launch { showExportError(exportCsv(context, viewModel.exportRows())) } },
                    onPdf = {
                        scope.launch { showExportError(exportPdf(context, viewModel.exportRows(), periodTitle)) }
                    },
                )
            },
        ) { padding ->
            JournalList(ui, periodTitle, padding, viewModel, onAdd, onAddForWeek)
        }
    }
}

/** "Deleted · Undo" for [UNDO_WINDOW_MS]; the row leaves the database only when it ends without Undo. */
@Composable
private fun UndoDeleteSnackbarEffect(viewModel: PaycheckJournalViewModel, snackbarHostState: SnackbarHostState) {
    val deletedMessage = stringResource(R.string.paycheck_deleted)
    val undoLabel = stringResource(R.string.common_undo)
    LaunchedEffect(viewModel) {
        viewModel.journalEvents.collect { event ->
            if (event !is PaycheckJournalEvent.Deleted) return@collect
            val result = try {
                withTimeoutOrNull(UNDO_WINDOW_MS) {
                    snackbarHostState.showSnackbar(deletedMessage, undoLabel, duration = SnackbarDuration.Indefinite)
                }
            } catch (e: CancellationException) {
                viewModel.commitDelete(event.id)
                throw e
            }
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoDelete(event.id)
            } else {
                viewModel.commitDelete(event.id)
            }
        }
    }
}

@Composable
private fun JournalSheets(ui: PaycheckJournalUiState, viewModel: PaycheckJournalViewModel, openFile: FileOpener) {
    val editor by viewModel.editor.state.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf<Paycheck?>(null) }
    val attachLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.editor.attachOriginal(uri)
    }
    ui.detail?.let { row ->
        PaycheckDetailSheet(
            row = row,
            fileAvailable = ui.detailFileAvailable,
            onDismiss = viewModel::closeDetail,
            onEdit = viewModel::editFromDetail,
            onDelete = { confirmDelete = row.paycheck },
            onOpenFile = { openFile(row.paycheck.sourceFilePath, row.paycheck.sourceFileName) },
        )
    }
    editor?.let { state ->
        PaycheckEditorSheet(
            editor = state,
            isSaving = ui.isSaving,
            controller = viewModel.editor,
            onOpenFile = { openFile(state.sourceFilePath, state.sourceFileName) },
            onAttachFile = { attachLauncher.launch(arrayOf("application/pdf", "image/*")) },
        )
    }
    confirmDelete?.let { paycheck ->
        DeleteConfirmDialog(
            onConfirm = {
                confirmDelete = null
                viewModel.delete(paycheck)
            },
            onDismiss = { confirmDelete = null },
        )
    }
}

@Composable
private fun JournalList(
    ui: PaycheckJournalUiState,
    periodTitle: String,
    padding: PaddingValues,
    viewModel: PaycheckJournalViewModel,
    onAdd: () -> Unit,
    onAddForWeek: (Int, Int) -> Unit,
) {
    val page = if (LocalOledDarkEnabled.current) SoftUiColors.BackgroundOled else LocalBrandPalette.current.page
    val phase = rememberHeldScreenPhase(ui.phase)
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(page)
            .padding(padding)
            .imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(contentType = "header") {
            JournalHeader(ui, periodTitle, viewModel, onAddForWeek)
        }
        when (phase) {
            ScreenPhase.Loading -> item(contentType = "status") { ScreenLoading() }

            ScreenPhase.Error -> item(contentType = "status") { ScreenLoadError(onRetry = viewModel::retry) }

            ScreenPhase.Empty -> item(contentType = "empty") {
                JournalEmpty(ui, onAdd = onAdd, onClearSearch = { viewModel.setSearchQuery("") })
            }

            ScreenPhase.Content -> items(ui.rows, key = { it.paycheck.id }, contentType = { "paycheck" }) { row ->
                PaycheckCard(
                    row = row,
                    modifier = Modifier.animateItem(),
                    onClick = { viewModel.openDetail(row.paycheck) },
                )
            }
        }
    }
}

@Composable
private fun JournalHeader(
    ui: PaycheckJournalUiState,
    periodTitle: String,
    viewModel: PaycheckJournalViewModel,
    onAddForWeek: (Int, Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PaycheckPeriodTabs(selected = ui.selection.period, onSelect = viewModel::selectPeriod)
        if (ui.selection.hasStepper) {
            PaycheckPeriodStepper(
                title = periodTitle,
                onPrevious = { viewModel.stepPeriod(-1) },
                onNext = { viewModel.stepPeriod(1) },
                nextEnabled = ui.canStepNext,
            )
        }
        if (ui.searchOpen) {
            OutlinedTextField(
                value = ui.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = AppTextFieldDefaults.inputColor()),
                label = {
                    Text(stringResource(R.string.paycheck_search_hint), color = AppTextFieldDefaults.hintColor())
                },
                shape = RoundedCornerShape(14.dp),
                colors = AppTextFieldDefaults.outlined(),
            )
        }
        if (ui.hasAnyPaycheck) {
            PaycheckHeroCard(title = periodTitle, summary = ui.summary)
        }
        ui.missing?.let { banner ->
            PaycheckMissingWeekBanner(
                banner = banner,
                onAdd = { onAddForWeek(banner.week.weekNumber, banner.week.year) },
                onOffDuty = { viewModel.markOffDuty(banner.weekStartDate) },
            )
        }
    }
}

@Composable
private fun JournalEmpty(ui: PaycheckJournalUiState, onAdd: () -> Unit, onClearSearch: () -> Unit) {
    val searching = ui.searchOpen && ui.searchQuery.isNotBlank()
    EmptyState(
        icon = AppIcons.Payments,
        title = stringResource(
            when {
                searching -> R.string.paycheck_empty_search
                !ui.hasAnyPaycheck -> R.string.paycheck_empty_all
                ui.selection.period == PaycheckPeriod.WEEK -> R.string.paycheck_empty_week
                else -> R.string.paycheck_empty_period
            },
        ),
        message = stringResource(R.string.empty_paycheck_message),
        primaryAction = {
            if (!searching) EmptyStateButton(label = stringResource(R.string.empty_add_paycheck), onClick = onAdd)
        },
        secondaryAction = {
            if (searching) {
                EmptyStateSecondaryButton(
                    label = stringResource(R.string.p0_06_paycheck_clear_search),
                    onClick = onClearSearch,
                )
            }
        },
    )
}

@Composable
private fun AddFab(onAdd: () -> Unit) {
    val tc = LocalTruckColors.current
    ExtendedFloatingActionButton(
        onClick = onAdd,
        containerColor = tc.AccentPrimary,
        contentColor = tc.OnAccent,
        icon = { Icon(AppIcons.Add, contentDescription = null) },
        text = { Text(stringResource(R.string.paycheck_add_fab)) },
    )
}

@Composable
private fun ExportAction(enabled: Boolean, onCsv: () -> Unit, onPdf: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        SoftActionChip(
            icon = AppIcons.Share,
            contentDescription = stringResource(R.string.paycheck_export_title),
            onClick = { if (enabled) open = true },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.paycheck_export_csv)) },
                onClick = {
                    open = false
                    onCsv()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.paycheck_export_pdf)) },
                onClick = {
                    open = false
                    onPdf()
                },
            )
        }
    }
}

@Composable
private fun DeleteConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val tc = LocalTruckColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tc.CardBackground,
        title = { Text(stringResource(R.string.paycheck_delete_title), color = tc.TextPrimary) },
        text = { Text(stringResource(R.string.paycheck_delete_message), color = tc.TextSecondary) },
        confirmButton = {
            TlTextButton(onClick = onConfirm) { Text(stringResource(R.string.common_delete), color = tc.AccentExpense) }
        },
        dismissButton = {
            TlTextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
internal fun PaycheckMidnightTheme(content: @Composable () -> Unit) {
    val oled = LocalOledDarkEnabled.current
    val scheme = remember(oled) { overlayOledIfNeeded(forestDarkColorScheme(), oled) }
    val trucks = remember(scheme) { truckPaletteFrom(scheme, SemanticColors.Dark) }
    CompositionLocalProvider(
        LocalTruckColors provides trucks,
        LocalBrandPalette provides BrandPalettes.Dark,
        LocalSemanticColors provides SemanticColors.Dark,
    ) {
        MaterialTheme(colorScheme = scheme, typography = Typography, shapes = Shapes, content = content)
    }
}
