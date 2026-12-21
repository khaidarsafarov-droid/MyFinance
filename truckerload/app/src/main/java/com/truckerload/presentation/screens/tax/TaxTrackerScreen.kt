@file:Suppress("ktlint")

package com.truckerload.presentation.screens.tax

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.tax.DriverType
import com.truckerload.presentation.components.DashboardHero
import com.truckerload.presentation.components.TlButton
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.components.verticalContentScroll
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.BentoGlassTheme
import com.truckerload.presentation.theme.FinanceCockpitColors
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.components.PdfSharePreviewSheet
import com.truckerload.utils.AccountantExportShare
import com.truckerload.utils.pdf.PdfPreviewRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaxTrackerScreen(onBack: () -> Unit) {
    val tc = LocalTruckColors.current
    val context = LocalContext.current
    val viewModel: TaxTrackerViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var showSendSheet by remember { mutableStateOf(false) }
    var showProfileSheet by remember { mutableStateOf(false) }
    var showPaymentSheet by remember { mutableStateOf(false) }
    var showPerDiemSheet by remember { mutableStateOf(false) }
    var previewPdf by remember { mutableStateOf<PdfPreviewRequest?>(null) }
    val resources = LocalResources.current
    val taxSendTitle = stringResource(R.string.tax_send_title)
    val taxChooserTitle = stringResource(R.string.tax_send_chooser_title)

    LaunchedEffect(uiState.shareReady) {
        val file = uiState.shareReady ?: return@LaunchedEffect
        if (file.extension.equals("pdf", ignoreCase = true)) {
            previewPdf = PdfPreviewRequest(
                file = file,
                title = taxSendTitle,
                subject = file.nameWithoutExtension,
                body = resources.getString(R.string.tax_send_share_body, file.name),
                chooserTitle = taxChooserTitle,
            )
        } else {
            runCatching { AccountantExportShare.shareWorkbook(context, file) }
        }
        viewModel.consumeShareReady()
        showSendSheet = false
    }
    previewPdf?.let { request ->
        PdfSharePreviewSheet(
            request = request,
            onDismiss = { previewPdf = null },
            onShare = { AccountantExportShare.shareWorkbook(context, request.file) },
        )
    }

    Scaffold(
        containerColor = BentoGlassTheme.ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            DashboardHero(
                title = stringResource(R.string.tax_title),
                showBack = true,
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = { showSendSheet = true },
                        enabled = !uiState.isExporting && !uiState.isLoading,
                    ) {
                        Icon(
                            AppIcons.Share,
                            contentDescription = stringResource(R.string.tax_send_title),
                            tint = Color.White,
                        )
                    }
                },
            )
        },
    ) { padding ->
        var refreshing by remember { mutableStateOf(false) }
        val pullRefreshState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                refreshing = true
                viewModel.refresh()
                scope.launch {
                    delay(800)
                    refreshing = false
                }
            },
            modifier = Modifier.fillMaxSize(),
            state = pullRefreshState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalContentScroll()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TaxYearSelector(
                    year = uiState.year,
                    onYearChange = viewModel::setYear,
                )
                TaxProfileChip(uiState.driverType, uiState.filingStatus) { showProfileSheet = true }
                uiState.result?.takeIf { it.usesLatestTable }?.let { r ->
                    Text(
                        stringResource(R.string.tax_latest_table_banner, r.tableYear, uiState.year),
                        style = MaterialTheme.typography.bodySmall,
                        color = FinanceCockpitColors.SalaryAccent,
                    )
                }
                if (uiState.isLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (uiState.income.missingGrossCount > 0) {
                    MissingGrossBanner(
                        count = uiState.income.missingGrossCount,
                        netCents = uiState.income.missingGrossNetCents,
                        allowNet = uiState.allowNetFallback,
                        onAllowNet = viewModel::setAllowNetFallback,
                    )
                }

                if (uiState.summaryOnly) {
                    W2SummaryCard(
                        grossCents = uiState.income.paychecksGrossCents,
                        netCents = uiState.income.paychecksNetCents,
                        outOfPocketCents = uiState.deductions.otherExpensesCents,
                    )
                } else {
                    uiState.plan?.let { plan ->
                        QuarterlyPlanCard(
                            plan = plan,
                            onMode = viewModel::setQuarterlyMode,
                            onRecord = { showPaymentSheet = true },
                            onSetPrior = { showProfileSheet = true },
                        )
                    }
                    TaxEstimateCards(uiState, onEditPerDiem = { showPerDiemSheet = true })
                }

                TlButton(
                    onClick = { showSendSheet = true },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !uiState.isExporting,
                ) {
                    Text(stringResource(R.string.tax_send_title))
                }
                TaxScreenFooter(uiState)
            }
        }
    }

    if (showProfileSheet) {
        TaxProfileSheet(
            driverType = uiState.driverType,
            inferred = uiState.driverTypeInferred,
            filingStatus = uiState.filingStatus,
            onDriverType = viewModel::setDriverType,
            onFilingStatus = viewModel::setFilingStatus,
            onDismiss = { showProfileSheet = false },
        ) {
            if (!uiState.summaryOnly) {
                QuarterlyProfileSection(
                    taxYear = uiState.year,
                    mode = uiState.settings.quarterlyMode,
                    priorYearTaxCents = uiState.settings.priorYearTaxFor(uiState.year),
                    priorYearHighAgi = uiState.settings.priorYearHighAgiFor(uiState.year),
                    onMode = viewModel::setQuarterlyMode,
                    onPriorYear = { cents, highAgi -> viewModel.setPriorYear(uiState.year, cents, highAgi) },
                )
            }
        }
    }
    if (showPaymentSheet) {
        RecordPaymentSheet(
            taxYear = uiState.year,
            plan = uiState.plan,
            payments = uiState.payments,
            onSave = viewModel::recordPayment,
            onDelete = viewModel::deletePayment,
            onDismiss = { showPaymentSheet = false },
        )
    }
    if (showPerDiemSheet) {
        PerDiemCalendarSheet(
            uiState = uiState,
            onToggle = viewModel::togglePerDiemDate,
            onMonthChange = viewModel::setCalendarMonth,
            onDismiss = { showPerDiemSheet = false },
        )
    }
    if (showSendSheet) {
        TaxSendDataSheet(
            year = uiState.year,
            exporting = uiState.isExporting,
            onDismiss = { showSendSheet = false },
            onSend = viewModel::sendWorkbook,
        )
    }
}

// One scrolling column of glass cards, same layout the screen always had.
@Suppress("LongMethod")
@Composable
private fun TaxEstimateCards(uiState: TaxTrackerUiState, onEditPerDiem: () -> Unit) {
    val tc = LocalTruckColors.current
    val result = uiState.result
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.tax_income),
                style = MaterialTheme.typography.titleSmall,
                color = tc.TextPrimary,
            )
            Text(
                money(uiState.income.incomeCents),
                style = MaterialTheme.typography.headlineMedium,
                color = FinanceCockpitColors.SalaryAccent,
            )
            Text(
                if (uiState.driverType == DriverType.OWNER_OPERATOR_AUTHORITY) {
                    stringResource(
                        R.string.tax_income_source_loads,
                        money(uiState.income.loadGrossCents),
                        money(uiState.income.loadPenaltiesCents),
                    )
                } else {
                    stringResource(R.string.tax_income_source_paychecks, uiState.income.paycheckCount)
                },
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (uiState.driverType != DriverType.OWNER_OPERATOR_AUTHORITY) {
                YearShiftNote(uiState.yearShifts, uiState.year)
            }
        }
    }

    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                stringResource(R.string.tax_deductions),
                style = MaterialTheme.typography.titleSmall,
                color = tc.TextPrimary,
            )
            Text(
                stringResource(R.string.tax_diesel_deduction, money(uiState.deductions.fuelCents)),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.AccentExpense,
            )
            TaxDeductionLine(
                stringResource(R.string.tax_maintenance_deduction, money(uiState.deductions.maintenanceCents)),
            )
            TaxDeductionLine(stringResource(R.string.tax_misc_deduction, money(uiState.deductions.otherExpensesCents)))
            Text(
                stringResource(
                    R.string.tax_per_diem,
                    uiState.perDiemDays,
                    money(uiState.perDiemCents),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.AccentExpense,
            )
            Text(
                stringResource(R.string.tax_per_diem_hint),
                style = MaterialTheme.typography.labelSmall,
                color = tc.TextLabel,
            )
            TlTextButton(onClick = onEditPerDiem) { Text(stringResource(R.string.tax_per_diem_edit)) }
            Text(
                stringResource(
                    R.string.tax_total_deductions,
                    money(uiState.deductions.totalCents + uiState.perDiemCents),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.TextSecondary,
            )
        }
    }

    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            TaxableIncomeSteps(uiState)
            Text(
                stringResource(R.string.taxable_income),
                style = MaterialTheme.typography.titleSmall,
                color = tc.TextPrimary,
            )
            Text(
                money(result?.taxableIncomeCents ?: 0L),
                style = MaterialTheme.typography.titleMedium,
                color = tc.TextPrimary,
            )
        }
    }

    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.tax_se_tax, money(result?.seTaxCents ?: 0L)),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.TextSecondary,
            )
            Text(
                stringResource(R.string.tax_federal_tax, money(result?.federalIncomeTaxCents ?: 0L)),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.TextSecondary,
            )
            Text(
                stringResource(R.string.tax_total_owed, money(result?.totalEstimatedTaxCents ?: 0L)),
                style = MaterialTheme.typography.headlineSmall,
                color = tc.AccentExpense,
            )
        }
    }
}

@Composable
private fun TaxScreenFooter(uiState: TaxTrackerUiState) {
    val tc = LocalTruckColors.current
    uiState.exportMessage?.let { msg ->
        Text(
            msg,
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
        )
    }
    uiState.errorMessage?.let { msg ->
        Text(
            msg,
            style = MaterialTheme.typography.bodySmall,
            color = tc.AccentExpense,
        )
    }

    Text(
        stringResource(R.string.tax_disclaimer),
        style = MaterialTheme.typography.labelSmall,
        color = tc.TextLabel,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun TaxYearSelector(
    year: Int,
    onYearChange: (Int) -> Unit,
) {
    val tc = LocalTruckColors.current
    val current = Calendar.getInstance().get(Calendar.YEAR)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = { onYearChange(year - 1) }) {
            Text("‹ ${year - 1}", color = tc.TextPrimary)
        }
        Text(
            text = year.toString(),
            style = MaterialTheme.typography.titleLarge,
            color = tc.TextPrimary,
        )
        TextButton(
            onClick = { onYearChange(year + 1) },
            enabled = year < current,
        ) {
            Text("${year + 1} ›", color = if (year < current) tc.TextPrimary else tc.TextLabel)
        }
    }
}

@Composable
private fun TaxDeductionLine(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = LocalTruckColors.current.AccentExpense)
}

/** Schedule C profit → minus half SE tax and the standard deduction → taxable income (audit G3-17). */
@Composable
private fun TaxableIncomeSteps(uiState: TaxTrackerUiState) {
    val tc = LocalTruckColors.current
    val r = uiState.result ?: return
    Text(
        stringResource(R.string.tax_net_profit, money(r.scheduleCProfitCents)),
        style = MaterialTheme.typography.bodyMedium,
        color = tc.TextSecondary,
    )
    TaxDeductionLine(stringResource(R.string.tax_half_se_deduction, money(r.halfSeDeductionCents)))
    TaxDeductionLine(
        stringResource(
            R.string.tax_standard_deduction,
            stringResource(uiState.filingStatus.label()),
            r.tableYear,
            money(r.standardDeductionCents),
        ),
    )
    if (r.tableYear != uiState.year && !r.usesLatestTable) {
        Text(
            stringResource(R.string.tax_table_year_note, uiState.year, r.tableYear),
            style = MaterialTheme.typography.labelSmall,
            color = tc.TextLabel,
        )
    }
    Spacer(Modifier.height(8.dp))
}
