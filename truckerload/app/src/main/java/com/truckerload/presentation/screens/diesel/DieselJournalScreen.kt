@file:Suppress(
    "ktlint:standard:blank-line-between-when-conditions",
    "ktlint:standard:import-ordering",
    "ktlint:standard:function-signature",
)

package com.truckerload.presentation.screens.diesel

import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import com.truckerload.domain.share.ShareImportDestination
import com.truckerload.share.ShareHandoffEffect
import com.truckerload.share.SmartImportBanner
import com.truckerload.share.contentUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.presentation.ScreenPhase
import com.truckerload.presentation.components.EmptyState
import com.truckerload.presentation.components.EmptyStateButton
import com.truckerload.presentation.components.EmptyStateSecondaryButton
import com.truckerload.presentation.components.EmptyStateTextAction
import com.truckerload.presentation.theme.rememberHeldScreenPhase
import com.truckerload.presentation.components.ScreenLoadError
import com.truckerload.presentation.components.ScreenLoading
import com.truckerload.presentation.components.SoftActionChip
import com.truckerload.presentation.components.SoftAppPageScaffold
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.screens.add.JournalDatePickerDialog
import com.truckerload.presentation.screens.add.JournalWeekSelectorRow
import com.truckerload.presentation.components.LocalWinCelebration
import com.truckerload.presentation.motion.rememberEntranceWindow
import com.truckerload.presentation.motion.staggeredEntrance
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.UiDimens
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.presentation.utils.buttonTap
import com.truckerload.utils.formatIsoDateForDisplay
import com.truckerload.utils.dateStringToUtcDatePickerMillis
import com.truckerload.utils.utcDatePickerMillisToDateString

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DieselJournalScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEditDiesel: (Int) -> Unit,
    onScan: () -> Unit = {},
) {
    val tc = LocalTruckColors.current
    val viewModel: DieselJournalViewModel = hiltViewModel()
    val importViewModel: DieselImportViewModel = hiltViewModel()
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    ShareHandoffEffect(ShareImportDestination.DIESEL_SPREADSHEET) { files ->
        files.firstNotNullOfOrNull { it.contentUri(context) }?.let { importViewModel.parseFile(it) }
    }
    val importState by importViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val celebration = LocalWinCelebration.current
    var showDatePicker by remember { mutableStateOf(false) }

    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            importViewModel.parseFile(uri)
        }
    }

    LaunchedEffect(importState) {
        when (val state = importState) {
            is DieselImportUiState.Error -> {
                snackbarHostState.showSnackbar(state.message)
                importViewModel.dismiss()
            }
            is DieselImportUiState.Success -> {
                snackbarHostState.showSnackbar(state.message)
                importViewModel.dismiss()
                celebration.play()
            }
            else -> Unit
        }
    }

    if (showDatePicker) {
        val initial = ui.selectedDateIso?.let { dateStringToUtcDatePickerMillis(it) }
            ?: System.currentTimeMillis()
        JournalDatePickerDialog(
            recordedAtMillis = System.currentTimeMillis(),
            initialDateMillis = initial,
            onDismiss = { showDatePicker = false },
            onConfirm = { utcMillis ->
                viewModel.selectDate(utcDatePickerMillisToDateString(utcMillis))
            },
        )
    }

    if (importState is DieselImportUiState.Review) {
        val reviewState = importState as DieselImportUiState.Review
        DieselImportReviewSheet(
            review = reviewState.review,
            isApplying = reviewState.isApplying,
            onDismiss = importViewModel::dismiss,
            onApply = importViewModel::apply,
            onEditExisting = { id ->
                importViewModel.dismiss()
                onEditDiesel(id)
            },
        )
    }

    SoftAppPageScaffold(
        title = stringResource(R.string.diesel_title),
        useDashboardHero = true,
        showBack = true,
        onBack = onBack,
        showPhoneMenu = false,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        actions = {
            SoftActionChip(
                icon = AppIcons.FileDownload,
                contentDescription = stringResource(R.string.diesel_import_action),
                onClick = {
                    fileLauncher.launch(dieselImportMimeTypes)
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAdd,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp),
                modifier = Modifier.size(UiDimens.FabSize),
            ) {
                Icon(
                    imageVector = AppIcons.Add,
                    contentDescription = stringResource(R.string.add_diesel_title),
                    modifier = Modifier.size(UiDimens.IconButton),
                )
            }
        },
    ) { padding ->
        val phase = rememberHeldScreenPhase(ui.phase)
        val playEntrance = rememberEntranceWindow(ui.weekNumber)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(contentType = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmartImportBanner()
                    JournalWeekSelectorRow(
                        weekNumber = ui.weekNumber,
                        weekLabel = ui.weekLabel,
                        onPreviousWeek = viewModel::selectPreviousWeek,
                        onNextWeek = viewModel::selectNextWeek,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.diesel_filter_all_days),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (ui.selectedDateIso == null) tc.AccentPrimary else tc.TextSecondary,
                            modifier = Modifier
                                .heightIn(min = UiDimens.TouchTarget)
                                .buttonTap(onClick = viewModel::clearDateFilter)
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                        )
                        Text(
                            text = ui.selectedDateIso?.let { iso ->
                                formatIsoDateForDisplay(iso, LocalLocale.current.platformLocale)
                            }
                                ?: stringResource(R.string.diesel_filter_pick_date),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (ui.selectedDateIso != null) tc.AccentPrimary else tc.TextSecondary,
                            modifier = Modifier
                                .heightIn(min = UiDimens.TouchTarget)
                                .buttonTap(onClick = { showDatePicker = true })
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.diesel_week_total,
                            MoneyFormat.formatCurrency(ui.weekTotal, decimals = 2),
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = tc.TextPrimary,
                    )
                }
            }
            if (importState is DieselImportUiState.Loading) {
                item(contentType = "status") {
                    Text(
                        text = stringResource(R.string.diesel_import_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tc.TextSecondary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            when (phase) {
                ScreenPhase.Loading -> item(contentType = "status") { ScreenLoading() }
                ScreenPhase.Error -> item(contentType = "status") { ScreenLoadError(onRetry = viewModel::retry) }
                ScreenPhase.Empty -> item(contentType = "empty") {
                    EmptyState(
                        icon = AppIcons.LocalGasStation,
                        title = stringResource(
                            if (ui.selectedDateIso != null) R.string.diesel_empty_day else R.string.diesel_empty_week,
                        ),
                        message = stringResource(
                            if (ui.selectedDateIso != null) {
                                R.string.diesel_empty_day_detail
                            } else {
                                R.string.empty_diesel_detail
                            },
                        ),
                        primaryAction = {
                            EmptyStateButton(
                                label = stringResource(R.string.empty_log_diesel),
                                onClick = onAdd,
                                icon = AppIcons.Add,
                            )
                        },
                        secondaryAction = {
                            EmptyStateSecondaryButton(
                                label = stringResource(R.string.empty_scan_receipt),
                                onClick = onScan,
                                icon = AppIcons.PhotoCamera,
                            )
                        },
                        tertiaryAction = {
                            EmptyStateTextAction(
                                label = stringResource(R.string.diesel_import_action),
                                onClick = { fileLauncher.launch(dieselImportMimeTypes) },
                            )
                        },
                    )
                }
                ScreenPhase.Content -> items(
                    count = ui.entries.size,
                    key = { ui.entries[it].id },
                    contentType = { "fill" },
                ) { index ->
                    val fill = ui.entries[index]
                    DieselFillCard(
                        diesel = fill,
                        onClick = { onEditDiesel(fill.id) },
                        modifier = Modifier.animateItem().staggeredEntrance(index, playEntrance),
                    )
                }
            }
        }
    }
}

/** .xlsx and CSV only. BIFF .xls is not parsed, so it is not offered in the picker. */
private val dieselImportMimeTypes = arrayOf(
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "text/csv",
    "text/comma-separated-values",
    "application/csv",
)
