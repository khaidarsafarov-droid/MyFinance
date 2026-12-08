@file:Suppress("ktlint")

package com.truckerload.presentation.screens.expenses

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.share.ShareImportDestination
import com.truckerload.share.ShareHandoffEffect
import com.truckerload.share.contentUri
import com.truckerload.utils.MiscExpenseReceiptStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.truckerload.domain.model.MiscExpense
import com.truckerload.presentation.ScreenPhase
import com.truckerload.presentation.components.EmptyState
import com.truckerload.presentation.components.EmptyStateButton
import com.truckerload.presentation.components.ScreenLoadError
import com.truckerload.presentation.components.ScreenLoading
import com.truckerload.presentation.components.SoftActionChip
import com.truckerload.presentation.components.SoftAppPageScaffold
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppTypography
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.UiDimens
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.utils.MiscExpenseExporter
import kotlinx.coroutines.launch

@Composable
fun MiscExpenseScreen(
    onBack: () -> Unit,
) {
    val tc = LocalTruckColors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val viewModel: MiscExpenseViewModel = hiltViewModel()
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    ShareHandoffEffect(ShareImportDestination.MISC_EXPENSES) { files ->
        val uri = files.firstOrNull()?.contentUri(context) ?: return@ShareHandoffEffect
        val path = withContext(Dispatchers.IO) {
            MiscExpenseReceiptStore.persistFromUri(context, uri)
        }
        if (path != null) viewModel.openNewWithReceipt(path)
    }
    val scope = rememberCoroutineScope()

    val editor = ui.editor
    when {
        ui.confirmDeleteId != null -> {
            MiscExpenseDeleteConfirmDialog(
                onDismiss = viewModel::dismissDeleteConfirm,
                onConfirm = viewModel::confirmDelete,
            )
        }
        editor != null -> {
            MiscExpenseEditorDialog(
                editor = editor,
                isSaving = ui.isSaving,
                onDismiss = viewModel::dismissEditor,
                onChange = viewModel::updateEditor,
                onSave = viewModel::save,
                onDelete = viewModel::requestDelete,
            )
        }
    }

    SoftAppPageScaffold(
        title = stringResource(R.string.misc_expense_title),
        useDashboardHero = true,
        showBack = true,
        onBack = onBack,
        showPhoneMenu = false,
        actions = {
            SoftActionChip(
                icon = AppIcons.Share,
                contentDescription = stringResource(R.string.misc_expense_send_title),
                onClick = {
                    if (ui.phase != ScreenPhase.Content || ui.entries.isEmpty()) {
                        Toast.makeText(
                            context,
                            resources.getString(R.string.misc_expense_send_empty),
                            Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        scope.launch {
                            runCatching {
                                val file = withContext(Dispatchers.IO) {
                                    MiscExpenseExporter.writeCsvFile(context, ui.entries)
                                }
                                MiscExpenseExporter.shareCsv(context, file)
                            }.onFailure {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.misc_expense_send_error),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = viewModel::openNew,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(UiDimens.FabSize),
            ) {
                Icon(
                    AppIcons.Add,
                    contentDescription = stringResource(R.string.misc_expense_add),
                )
            }
        },
    ) { padding ->
        val phase = com.truckerload.presentation.theme.rememberHeldScreenPhase(ui.phase)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(contentType = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.misc_expense_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tc.TextSecondary,
                    )
                    Text(
                        text = stringResource(
                            R.string.misc_expense_total,
                            MoneyFormat.formatCurrency(ui.total, decimals = 2),
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = tc.TextPrimary,
                    )
                }
            }
            when (phase) {
                ScreenPhase.Loading -> item(contentType = "status") { ScreenLoading() }
                ScreenPhase.Error -> item(contentType = "status") { ScreenLoadError(onRetry = viewModel::retry) }
                ScreenPhase.Empty -> item(contentType = "empty") {
                    EmptyState(
                        icon = AppIcons.Receipt,
                        title = stringResource(R.string.misc_expense_empty),
                        message = stringResource(R.string.empty_expense_message),
                        primaryAction = {
                            EmptyStateButton(
                                label = stringResource(R.string.empty_add_expense),
                                onClick = viewModel::openNew,
                            )
                        },
                    )
                }
                ScreenPhase.Content -> items(ui.entries, key = { it.id }, contentType = { "expense" }) { expense ->
                    MiscExpenseCard(
                        expense = expense,
                        modifier = Modifier.animateItem(),
                        onClick = { viewModel.openExisting(expense) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MiscExpenseCard(
    expense: MiscExpense,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tc = LocalTruckColors.current
    BentoGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = isoToDisplayDate(expense.date, LocalLocale.current.platformLocale),
                    style = MaterialTheme.typography.titleSmall,
                    color = tc.TextPrimary,
                )
                Text(
                    text = MoneyFormat.formatCurrency(expense.amount, decimals = 2),
                    style = AppTypography.NumbersSmall,
                    color = tc.AccentExpense,
                )
            }
            Text(
                text = expense.description,
                style = MaterialTheme.typography.bodyMedium,
                color = tc.TextSecondary,
            )
            if (!expense.receiptPhotoPath.isNullOrBlank()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        AppIcons.PhotoCamera,
                        contentDescription = null,
                        tint = tc.Success,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.misc_expense_receipt_attached),
                        style = MaterialTheme.typography.labelMedium,
                        color = tc.Success,
                    )
                }
            }
        }
    }
}
