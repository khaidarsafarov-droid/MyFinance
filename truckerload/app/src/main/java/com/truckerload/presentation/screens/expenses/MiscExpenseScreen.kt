@file:Suppress("MaxLineLength")

package com.truckerload.presentation.screens.expenses

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.truckerload.domain.ingest.ExpenseScanSeed
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.domain.share.ShareImportDestination
import com.truckerload.presentation.ScreenPhase
import com.truckerload.presentation.components.EmptyState
import com.truckerload.presentation.components.EmptyStateButton
import com.truckerload.presentation.components.PdfSharePreviewSheet
import com.truckerload.presentation.components.ScreenLoadError
import com.truckerload.presentation.components.ScreenLoading
import com.truckerload.presentation.components.SoftActionChip
import com.truckerload.presentation.components.SoftAppPageScaffold
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.motion.rememberEntranceWindow
import com.truckerload.presentation.motion.searchResultsReveal
import com.truckerload.presentation.motion.staggeredEntrance
import com.truckerload.presentation.premium.PremiumPaywallOverlay
import com.truckerload.presentation.premium.rememberPremiumAccess
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.UiDimens
import com.truckerload.share.ShareHandoffEffect
import com.truckerload.share.SmartImportBanner
import com.truckerload.share.contentUri
import com.truckerload.utils.MiscExpenseExporter
import com.truckerload.utils.MiscExpenseReceiptStore
import com.truckerload.utils.pdf.PdfPreviewRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Undo window for a deleted expense (spec: 6 s, same on iOS). */
private const val UNDO_WINDOW_MS = 6_000L

@Composable
fun MiscExpenseScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val viewModel: MiscExpenseViewModel = hiltViewModel()
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    ExpenseHandoffEffect(viewModel)
    UndoDeleteEffect(viewModel, snackbarHostState)
    ExpenseSheets(ui, viewModel)
    SoftAppPageScaffold(
        title = stringResource(R.string.misc_expense_title),
        useDashboardHero = true,
        showBack = true,
        onBack = onBack,
        showPhoneMenu = false,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        actions = {
            if (ui.hasAny) {
                SoftActionChip(
                    icon = AppIcons.Search,
                    contentDescription = stringResource(R.string.paycheck_search_action),
                    onClick = viewModel::toggleSearch,
                )
            }
            ExpenseShareMenu(ui)
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = viewModel::openNew,
                containerColor = LocalTruckColors.current.AccentPrimary,
                contentColor = LocalTruckColors.current.OnAccent,
                modifier = Modifier.size(UiDimens.FabSize),
            ) {
                Icon(AppIcons.Add, contentDescription = stringResource(R.string.misc_expense_add))
            }
        },
    ) { padding ->
        val phase = com.truckerload.presentation.theme.rememberHeldScreenPhase(ui.phase)
        val playEntrance = rememberEntranceWindow(ui.filter)
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).searchResultsReveal(ui.filter.query),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(contentType = "smart-import") { SmartImportBanner() }
            when (phase) {
                ScreenPhase.Loading -> item(contentType = "status") { ScreenLoading() }
                ScreenPhase.Error -> item(contentType = "status") { ScreenLoadError(onRetry = viewModel::retry) }
                ScreenPhase.Empty -> if (!ui.hasAny) noExpensesYet(viewModel) else content(ui, viewModel, playEntrance)
                ScreenPhase.Content -> content(ui, viewModel, playEntrance)
            }
        }
    }
}

private fun LazyListScope.noExpensesYet(viewModel: MiscExpenseViewModel) {
    item(contentType = "empty") {
        EmptyState(
            icon = AppIcons.Receipt,
            title = stringResource(R.string.expense_empty_none),
            message = stringResource(R.string.empty_expense_message),
            primaryAction = {
                EmptyStateButton(label = stringResource(R.string.empty_add_expense), onClick = viewModel::openNew)
            },
        )
    }
}

private fun LazyListScope.content(ui: MiscExpenseUiState, viewModel: MiscExpenseViewModel, playEntrance: Boolean) {
    val window = ui.window ?: return
    item(contentType = "period") {
        ExpensePeriodBar(ui.filter, window, viewModel::selectPeriod, viewModel::stepPeriod)
    }
    ui.summary?.let { summary ->
        item(contentType = "hero") { ExpenseHeroCard(summary, ui.filter.pendingOnly, viewModel::togglePendingOnly) }
    }
    item(contentType = "chips") { ExpenseCategoryChips(ui.filter.category, viewModel::selectCategory) }
    if (ui.searchOpen) {
        item(contentType = "search") { ExpenseSearchField(ui.filter.query, viewModel::setQuery) }
    }
    if (ui.rows.isEmpty()) {
        item(contentType = "empty") {
            val title = periodTitle(ui.filter.kind, window)
            EmptyState(
                icon = AppIcons.Receipt,
                title = stringResource(R.string.expense_empty_filtered, title),
                message = "",
                primaryAction = {
                    EmptyStateButton(label = stringResource(R.string.expense_clear_filters), onClick = viewModel::clearFilters)
                },
            )
        }
        return
    }
    items(ui.rows.size, key = { ui.rows[it].id }, contentType = { "expense" }) { index ->
        val expense = ui.rows[index]
        val receipt = remember(expense.receiptFileName) {
            ExpenseReceiptUi(viewModel.receiptPath(expense), viewModel.receiptOnDisk(expense))
        }
        SwipeableExpenseCard(
            expense = expense,
            loadRef = expense.loadId?.let { ui.loadRefs[it] },
            receipt = receipt,
            onClick = { viewModel.openExisting(expense) },
            onDelete = { viewModel.requestDelete(expense.id) },
            onViewReceipt = viewModel::openViewer,
            onReattach = { viewModel.openExisting(expense) },
            onRemoveReceipt = { viewModel.removeMissingReceipt(expense) },
            modifier = Modifier.animateItem().staggeredEntrance(index, playEntrance),
        )
    }
}

@Composable
private fun ExpenseSheets(ui: MiscExpenseUiState, viewModel: MiscExpenseViewModel) {
    val editor = ui.editor
    if (editor != null) {
        MiscExpenseEditorSheet(
            editor = editor,
            loadOptions = ui.loadOptions,
            isSaving = ui.isSaving,
            onDismiss = viewModel::dismissEditor,
            onChange = viewModel::updateEditor,
            onSave = viewModel::save,
            onDelete = { viewModel.requestDelete() },
            onViewReceipt = viewModel::openViewer,
        )
    }
    if (ui.confirmDeleteId != null) {
        MiscExpenseDeleteConfirmDialog(onDismiss = viewModel::dismissDeleteConfirm, onConfirm = viewModel::confirmDelete)
    }
    ui.viewerPath?.let { path -> MiscExpenseReceiptViewer(path, onDismiss = viewModel::closeViewer) }
}

/** "Deleted · Undo" for [UNDO_WINDOW_MS]; the row leaves Room only when it ends without Undo. */
@Composable
private fun UndoDeleteEffect(viewModel: MiscExpenseViewModel, snackbarHostState: SnackbarHostState) {
    val deleted = stringResource(R.string.expense_deleted)
    val undo = stringResource(R.string.common_undo)
    LaunchedEffect(viewModel) {
        viewModel.expenseEvents.collect { event ->
            if (event !is MiscExpenseEvent.Deleted) return@collect
            val result = try {
                withTimeoutOrNull(UNDO_WINDOW_MS) {
                    snackbarHostState.showSnackbar(deleted, undo, duration = SnackbarDuration.Indefinite)
                }
            } catch (e: CancellationException) {
                viewModel.commitDelete(event.id)
                throw e
            }
            if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(event.id) else viewModel.commitDelete(event.id)
        }
    }
}

/** Text summary is free; CSV and receipt ZIP need the existing Premium (lock + paywall). */
@Suppress("LongMethod")
@Composable
private fun ExpenseShareMenu(ui: MiscExpenseUiState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val premium by rememberPremiumAccess().status.collectAsStateWithLifecycle()
    val unlocked = premium.allows(PremiumFeature.EXPENSE_EXPORT)
    var open by remember { mutableStateOf(false) }
    var paywall by remember { mutableStateOf(false) }
    var previewPdf by remember { mutableStateOf<PdfPreviewRequest?>(null) }
    val periodLabel = ui.window?.let { periodTitle(ui.filter.kind, it) }.orEmpty()
    val expenseTitle = stringResource(R.string.misc_expense_title)
    previewPdf?.let { request ->
        PdfSharePreviewSheet(
            request = request,
            onDismiss = { previewPdf = null },
            onShare = { MiscExpenseExporter.shareFile(context, request.file, "application/pdf") },
        )
    }
    val summaryText = expenseSummaryText(ui)
    if (paywall) PremiumPaywallOverlay(PremiumFeature.EXPENSE_EXPORT, onDismiss = { paywall = false })
    Box {
        SoftActionChip(
            icon = AppIcons.Share,
            contentDescription = stringResource(R.string.misc_expense_send_title),
            onClick = {
                if (ui.rows.isEmpty()) toast(context, R.string.misc_expense_send_empty) else open = true
            },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.expense_share_text)) },
                onClick = {
                    open = false
                    MiscExpenseExporter.shareText(context, summaryText)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.expense_share_pdf)) },
                trailingIcon = { if (!unlocked) Icon(AppIcons.Lock, contentDescription = null) },
                onClick = {
                    open = false
                    if (!unlocked) {
                        paywall = true
                    } else {
                        scope.launch {
                            val file = exportPdfFile(context, ui, periodLabel)
                            if (file != null) {
                                previewPdf = PdfPreviewRequest(
                                    file = file,
                                    title = expenseTitle,
                                    subject = file.nameWithoutExtension,
                                )
                            }
                        }
                    }
                },
            )
            listOf(false, true).forEach { zip ->
                DropdownMenuItem(
                    text = { Text(stringResource(if (zip) R.string.expense_share_zip else R.string.expense_share_csv)) },
                    trailingIcon = { if (!unlocked) Icon(AppIcons.Lock, contentDescription = null) },
                    onClick = {
                        open = false
                        if (!unlocked) {
                            paywall = true
                        } else {
                            scope.launch { exportFile(context, ui, zip) }
                        }
                    },
                )
            }
        }
    }
}

private suspend fun exportPdfFile(context: Context, ui: MiscExpenseUiState, periodLabel: String): java.io.File? {
    val window = ui.window ?: return null
    return runCatching {
        MiscExpenseExporter.writePdfFile(
            context = context,
            expenses = ui.rows,
            summary = ui.summary,
            loadRefs = ui.loadRefs,
            periodTitle = periodLabel,
            kind = ui.filter.kind,
            window = window,
        )
    }.onFailure { error ->
        if (error is CancellationException) throw error
        toast(context, R.string.misc_expense_send_error)
    }.getOrNull()
}

private suspend fun exportFile(context: Context, ui: MiscExpenseUiState, zip: Boolean) {
    val window = ui.window ?: return
    runCatching {
        if (zip) {
            val file = MiscExpenseExporter.writeReceiptZip(context, ui.rows, ui.loadRefs, ui.filter.kind, window)
            MiscExpenseExporter.shareFile(context, file, "application/zip")
        } else {
            val file = MiscExpenseExporter.writeCsvFile(context, ui.rows, ui.loadRefs, ui.filter.kind, window)
            MiscExpenseExporter.shareFile(context, file, "text/csv")
        }
    }.onFailure { error ->
        if (error is CancellationException) throw error
        toast(context, R.string.misc_expense_send_error)
    }
}

@Composable
private fun expenseSummaryText(ui: MiscExpenseUiState): String {
    val summary = ui.summary ?: return ""
    val window = ui.window ?: return ""
    val title = periodTitle(ui.filter.kind, window)
    return stringResource(
        R.string.expense_share_text_body,
        title,
        com.truckerload.presentation.utils.MoneyFormat.formatCurrency(summary.myCostCents / CENTS, decimals = 2),
        com.truckerload.presentation.utils.MoneyFormat.formatCurrency(summary.pendingCents / CENTS, decimals = 2),
        com.truckerload.presentation.utils.MoneyFormat.formatCurrency(summary.totalLoggedCents / CENTS, decimals = 2),
        summary.entryCount,
    )
}

private fun toast(context: Context, res: Int) {
    Toast.makeText(context, context.getString(res), Toast.LENGTH_SHORT).show()
}

private const val CENTS = 100.0

/** A file shared or scanned into Expenses opens a new expense with it as the receipt. */
@Composable
private fun ExpenseHandoffEffect(viewModel: MiscExpenseViewModel) {
    val context = LocalContext.current
    ShareHandoffEffect(ShareImportDestination.MISC_EXPENSES) { files ->
        val uri = files.firstOrNull()?.contentUri(context) ?: return@ShareHandoffEffect
        val path = withContext(Dispatchers.IO) { MiscExpenseReceiptStore.persistFromUri(context, uri) }
            ?: return@ShareHandoffEffect
        // A scan from the camera carries its recognized text: prefill the form from it.
        val kept = files.first()
        val text = kept.text
        if (text.isBlank()) {
            viewModel.openNewWithReceipt(path)
        } else {
            val seed = withContext(Dispatchers.Default) { ExpenseScanSeed.from(text) }
            viewModel.openNewFromScan(path, seed, kept.displayName)
        }
    }
}
