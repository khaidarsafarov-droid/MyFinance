package com.truckerload.presentation.screens.home

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.filter.LoadFilter
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.presentation.components.HomePeriodFilterDropdown
import com.truckerload.presentation.premium.PremiumPaywallOverlay
import com.truckerload.presentation.premium.rememberPremiumAccess
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.adaptiveHorizontalPadding
import com.truckerload.utils.PeriodReportFormat
import com.truckerload.utils.pdf.PdfPreviewRequest
import com.truckerload.presentation.components.PdfSharePreviewSheet
import com.truckerload.utils.PeriodReportReady
import com.truckerload.utils.PeriodReportShare
import com.truckerload.presentation.components.TlTextButton as TextButton

/**
 * One share icon. The dialog offers PDF or plain text, then the system share sheet
 * sends the period already selected on Home.
 */
@Suppress("LongMethod")
@Composable
internal fun rememberHomePeriodShare(state: HomeUiState, driverName: String): () -> Unit {
    val viewModel: PeriodReportViewModel = hiltViewModel()
    val context = LocalContext.current
    val failedMessage = stringResource(R.string.period_report_failed)
    val ready by viewModel.shareReady.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val preparing by viewModel.preparing.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var previewPdf by remember { mutableStateOf<PeriodReportReady?>(null) }
    var includeMaintenance by remember { mutableStateOf(true) }
    // Text summary is free; the PDF report is part of Premium export.
    val premium by rememberPremiumAccess().status.collectAsStateWithLifecycle()
    val pdfUnlocked = premium.allows(PremiumFeature.EXPORT)
    var paywallOpen by remember { mutableStateOf(false) }
    if (paywallOpen) {
        PremiumPaywallOverlay(PremiumFeature.EXPORT, onDismiss = { paywallOpen = false })
    }

    LaunchedEffect(ready) {
        val share = ready ?: return@LaunchedEffect
        open = false
        if (share.mime == PeriodReportShare.MIME_PDF && share.file != null) {
            previewPdf = share
        } else {
            runCatching { PeriodReportShare.share(context, share) }
                .onFailure {
                    Toast.makeText(context, failedMessage, Toast.LENGTH_LONG).show()
                }
        }
        viewModel.consumeShare()
    }
    previewPdf?.let { share ->
        share.file?.let { file ->
            PdfSharePreviewSheet(
                request = PdfPreviewRequest(
                    file = file,
                    title = share.subject,
                    subject = share.subject,
                    body = share.body,
                ),
                onDismiss = { previewPdf = null },
                onShare = { PeriodReportShare.share(context, share) },
            )
        }
    }
    LaunchedEffect(error) {
        val message = error ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        viewModel.consumeError()
    }
    if (open) {
        PeriodReportFormatDialog(
            preparing = preparing,
            includeMaintenance = includeMaintenance,
            onIncludeMaintenance = { includeMaintenance = it },
            onDismiss = { if (!preparing) open = false },
            onPick = { format ->
                if (format == PeriodReportFormat.PDF && !pdfUnlocked) {
                    open = false
                    paywallOpen = true
                } else {
                    viewModel.share(state, driverName, format, includeMaintenance)
                }
            },
        )
    }
    return { open = true }
}

@Composable
internal fun HomePeriodShareButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            Icons.Default.Share,
            contentDescription = stringResource(R.string.period_report_share),
            tint = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
internal fun HomeRecentHeader(
    uiState: HomeUiState,
    showFilter: Boolean,
    onFilterSelected: (LoadFilter) -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenMonthPicker: () -> Unit,
    onSelectAllLoads: () -> Unit = { onFilterSelected(LoadFilter.ALL) },
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.home_recent_loads),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            softWrap = true,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = adaptiveHorizontalPadding()),
        )
        if (showFilter) {
            HomePeriodFilterDropdown(
                currentFilter = uiState.filter,
                selectedYear = uiState.selectedYear,
                selectedDateLabel = uiState.selectedDateLabel,
                selectedWeekLabel = uiState.selectedWeekLabel,
                selectedMonthLabel = uiState.selectedMonthLabel,
                onFilterSelected = onFilterSelected,
                onOpenCalendar = onOpenCalendar,
                onOpenMonthPicker = onOpenMonthPicker,
                onSelectAllLoads = onSelectAllLoads,
            )
        }
    }
}

@Suppress("LongMethod")
@Composable
private fun PeriodReportFormatDialog(
    preparing: Boolean,
    includeMaintenance: Boolean,
    onIncludeMaintenance: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onPick: (PeriodReportFormat) -> Unit,
) {
    // Text summary is free; the PDF button names Premium until export is unlocked.
    val pdfOpen = rememberPremiumAccess().status.collectAsStateWithLifecycle().value.allows(PremiumFeature.EXPORT)
    val tc = LocalTruckColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tc.CardBackground,
        titleContentColor = tc.TextPrimary,
        textContentColor = tc.TextPrimary,
        title = { Text(stringResource(R.string.period_report_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (preparing) {
                    CircularProgressIndicator(color = tc.AccentPrimary)
                    Text(
                        text = stringResource(R.string.period_report_preparing),
                        color = tc.TextSecondary,
                    )
                }
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.period_report_include_maintenance),
                        color = tc.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    androidx.compose.material3.Switch(
                        checked = includeMaintenance,
                        onCheckedChange = onIncludeMaintenance,
                        enabled = !preparing,
                    )
                }
                TextButton(
                    onClick = { onPick(PeriodReportFormat.PDF) },
                    enabled = !preparing,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val pdfLabel = if (pdfOpen) {
                        R.string.period_report_as_pdf
                    } else {
                        R.string.period_report_as_pdf_premium
                    }
                    Text(stringResource(pdfLabel), color = tc.AccentPrimary)
                }
                TextButton(
                    onClick = { onPick(PeriodReportFormat.TEXT) },
                    enabled = !preparing,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.period_report_as_text), color = tc.AccentPrimary)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !preparing) {
                Text(stringResource(R.string.common_cancel), color = tc.AccentPrimary)
            }
        },
    )
}
