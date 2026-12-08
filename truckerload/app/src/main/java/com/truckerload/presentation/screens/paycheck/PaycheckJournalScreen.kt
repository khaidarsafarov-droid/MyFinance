@file:Suppress(
    "ktlint:standard:blank-line-between-when-conditions",
    "ktlint:standard:import-ordering",
    "ktlint:standard:function-signature",
    "ktlint:standard:indent",
)

package com.truckerload.presentation.screens.paycheck

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.presentation.ScreenPhase
import com.truckerload.presentation.components.EmptyState
import com.truckerload.presentation.components.EmptyStateButton
import com.truckerload.presentation.components.EmptyStateSecondaryButton
import com.truckerload.presentation.components.ScreenLoadError
import com.truckerload.presentation.components.ScreenLoading
import com.truckerload.presentation.components.SoftActionChip
import com.truckerload.presentation.components.SoftAppPageScaffold
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.screens.add.JournalWeekSelectorRow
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
import com.truckerload.presentation.theme.truckPaletteFrom
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.presentation.utils.buttonTap
import com.truckerload.utils.PaycheckSourceFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaycheckJournalScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
) {
    PaycheckMidnightTheme {
    val tc = LocalTruckColors.current
    val context = LocalContext.current
    val viewModel: PaycheckJournalViewModel = hiltViewModel()
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val fileMissing = stringResource(R.string.paycheck_file_missing)
    val fileOpenFailed = stringResource(R.string.paycheck_file_open_failed)
    val attachLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.attachOriginal(uri)
    }

    val editor = ui.editor
    if (editor != null) {
        PaycheckEditorDialog(
            editor = editor,
            isSaving = ui.isSaving,
            fileAvailable = editor.fileAvailable,
            onDismiss = viewModel::dismissEditor,
            onChange = viewModel::updateEditor,
            onSave = viewModel::saveEditor,
            onDelete = { showDeleteConfirm = true },
            onOpenFile = {
                if (!PaycheckSourceFiles.open(context, editor.sourceFilePath, editor.sourceFileName)) {
                    scope.launch { snackbarHostState.showSnackbar(fileOpenFailed) }
                }
            },
            onAttachFile = { attachLauncher.launch(arrayOf("*/*")) },
        )
    }

    if (showDeleteConfirm && editor != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.paycheck_delete_title)) },
            text = { Text(stringResource(R.string.paycheck_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteEditor()
                    },
                    enabled = !ui.isSaving,
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    val page = if (LocalOledDarkEnabled.current) SoftUiColors.BackgroundOled else LocalBrandPalette.current.page
    SoftAppPageScaffold(
        modifier = Modifier.fillMaxSize(),
        title = stringResource(R.string.paycheck_title),
        useDashboardHero = true,
        showBack = true,
        onBack = onBack,
        showPhoneMenu = false,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        actions = {
            SoftActionChip(
                icon = AppIcons.Add,
                contentDescription = stringResource(R.string.add_paycheck_title),
                onClick = onAdd,
            )
        },
    ) { padding ->
        val phase = com.truckerload.presentation.theme.rememberHeldScreenPhase(ui.phase)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(page)
                .padding(padding)
                .imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(contentType = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    JournalWeekSelectorRow(
                        weekNumber = ui.weekNumber,
                        weekLabel = ui.weekLabel,
                        onPreviousWeek = viewModel::selectPreviousWeek,
                        onNextWeek = viewModel::selectNextWeek,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(
                                if (ui.showAllWeeks) {
                                    R.string.paycheck_filter_this_week
                                } else {
                                    R.string.paycheck_filter_show_all_weeks
                                },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tc.AccentPrimary,
                            modifier = Modifier
                                .buttonTap(
                                    onClick = {
                                        if (ui.showAllWeeks) {
                                            viewModel.showThisWeek()
                                        } else {
                                            viewModel.showAllWeeks()
                                        }
                                    },
                                )
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                        )
                    }
                    OutlinedTextField(
                        value = ui.searchQuery,
                        onValueChange = viewModel::setSearchQuery,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = AppTextFieldDefaults.inputColor(),
                        ),
                        label = {
                            Text(
                                text = stringResource(R.string.paycheck_search_hint),
                                color = AppTextFieldDefaults.hintColor(),
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = AppTextFieldDefaults.outlined(),
                    )
                    Text(
                        text = stringResource(
                            when {
                                ui.searchQuery.isNotBlank() -> R.string.paycheck_search_total
                                ui.showAllWeeks -> R.string.paycheck_all_total
                                else -> R.string.paycheck_week_total
                            },
                            MoneyFormat.formatCurrency(ui.total, decimals = 2),
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = tc.TextPrimary,
                    )
                    if (phase == ScreenPhase.Content) {
                        Text(
                            text = stringResource(R.string.paycheck_journal_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = tc.TextSecondary,
                        )
                    }
                }
            }
            when (phase) {
                ScreenPhase.Loading -> item(contentType = "status") { ScreenLoading() }
                ScreenPhase.Error -> item(contentType = "status") { ScreenLoadError(onRetry = viewModel::retry) }
                ScreenPhase.Empty -> item(contentType = "empty") {
                    val searching = ui.searchQuery.isNotBlank()
                    EmptyState(
                        icon = AppIcons.Payments,
                        title = stringResource(
                            when {
                                searching -> R.string.paycheck_empty_search
                                ui.showAllWeeks -> R.string.paycheck_empty_all
                                else -> R.string.paycheck_empty_week
                            },
                        ),
                        message = stringResource(R.string.empty_paycheck_message),
                        primaryAction = {
                            if (!searching) {
                                EmptyStateButton(
                                    label = stringResource(R.string.empty_add_paycheck),
                                    onClick = onAdd,
                                )
                            }
                        },
                        secondaryAction = {
                            if (searching) {
                                EmptyStateSecondaryButton(
                                    label = stringResource(R.string.p0_06_paycheck_clear_search),
                                    onClick = { viewModel.setSearchQuery("") },
                                )
                            }
                        },
                    )
                }
                ScreenPhase.Content -> items(ui.entries, key = { it.id }, contentType = { "paycheck" }) { paycheck ->
                    PaycheckCard(
                        paycheck = paycheck,
                        modifier = Modifier.animateItem(),
                        onClick = { viewModel.openEditor(paycheck) },
                        onOpenFile = paycheck.sourceFileName?.takeIf { it.isNotBlank() }?.let {
                            {
                                scope.launch {
                                    val exists = withContext(Dispatchers.IO) {
                                        PaycheckSourceFiles.exists(context, paycheck.sourceFilePath)
                                    }
                                    if (exists) {
                                        val opened = PaycheckSourceFiles.open(
                                            context,
                                            paycheck.sourceFilePath,
                                            paycheck.sourceFileName,
                                        )
                                        if (!opened) snackbarHostState.showSnackbar(fileOpenFailed)
                                    } else {
                                        viewModel.openEditor(paycheck)
                                        snackbarHostState.showSnackbar(fileMissing)
                                    }
                                }
                            }
                        },
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun PaycheckMidnightTheme(content: @Composable () -> Unit) {
    val oled = LocalOledDarkEnabled.current
    val scheme = remember(oled) { overlayOledIfNeeded(forestDarkColorScheme(), oled) }
    val trucks = remember(scheme) { truckPaletteFrom(scheme, SemanticColors.Dark) }
    CompositionLocalProvider(
        LocalTruckColors provides trucks,
        LocalBrandPalette provides BrandPalettes.Dark,
        LocalSemanticColors provides SemanticColors.Dark,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography,
            shapes = Shapes,
            content = content,
        )
    }
}
