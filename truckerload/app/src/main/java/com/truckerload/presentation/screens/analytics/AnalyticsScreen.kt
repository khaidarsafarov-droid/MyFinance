package com.truckerload.presentation.screens.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.expense.ExpenseFilter
import com.truckerload.presentation.components.AnalyticsSkeleton
import com.truckerload.presentation.components.OriginAnchoredMenu
import com.truckerload.presentation.components.ScreenLoadError
import com.truckerload.presentation.components.SoftActionChip
import com.truckerload.presentation.components.SoftAppPageScaffold
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.motion.rememberEntranceWindow
import com.truckerload.presentation.motion.staggeredEntrance
import com.truckerload.presentation.screens.expenses.ExpensePeriodBar
import com.truckerload.presentation.screens.expenses.periodTitle
import com.truckerload.presentation.theme.BentoGlassScreenBackground
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.focusAfterNavigate
import com.truckerload.presentation.utils.TabletDashboardMaxWidth
import com.truckerload.presentation.utils.adaptiveHorizontalPadding
import com.truckerload.presentation.utils.centeredContentWidth
import com.truckerload.presentation.utils.useNavigationRail
import com.truckerload.presentation.components.PdfPreviewRequest
import com.truckerload.presentation.components.PdfSharePreviewSheet
import com.truckerload.utils.AnalyticsExportShare
import com.truckerload.utils.AnalyticsShareFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    onBack: () -> Unit = {},
    onLoadClick: (String) -> Unit = {},
    onAbout: () -> Unit = {},
    onImprove: () -> Unit = {},
    embedded: Boolean = false,
) {
    val context = LocalContext.current
    val viewModel: AnalyticsViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showShareDialog by remember { mutableStateOf(false) }
    var previewPdf by remember { mutableStateOf<AnalyticsShareReady?>(null) }
    val periodLabel = uiState.view?.let { periodTitle(it.kind, it.window) }.orEmpty()

    LaunchedEffect(uiState.shareReady) {
        val ready = uiState.shareReady ?: return@LaunchedEffect
        if (ready.format == AnalyticsShareFormat.PDF) {
            previewPdf = ready
        } else {
            runCatching {
                AnalyticsExportShare.shareReport(context, ready.file, ready.format, ready.caption)
            }.onFailure {
                android.widget.Toast.makeText(
                    context,
                    context.getString(R.string.analytics_share_failed),
                    android.widget.Toast.LENGTH_LONG,
                ).show()
            }
        }
        viewModel.clearShareReady()
    }
    previewPdf?.let { ready ->
        PdfSharePreviewSheet(
            request = PdfPreviewRequest(
                file = ready.file,
                title = stringResource(R.string.analytics_title),
                subject = ready.file.nameWithoutExtension,
                body = ready.caption,
                chooserTitle = stringResource(R.string.analytics_share_chooser),
            ),
            onDismiss = { previewPdf = null },
            onShare = { AnalyticsExportShare.shareReport(context, ready.file, ready.format, ready.caption) },
        )
    }

    LaunchedEffect(uiState.error, uiState.view) {
        val message = uiState.error ?: return@LaunchedEffect
        if (uiState.view == null) return@LaunchedEffect
        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
    }

    val tabletChrome = useNavigationRail()
    SoftAppPageScaffold(
        title = stringResource(R.string.analytics_title),
        useDashboardHero = true,
        subtitle = stringResource(R.string.analytics_subtitle),
        showBack = !embedded && !tabletChrome,
        onBack = onBack,
        showPhoneMenu = false,
        actions = {
            if (!embedded) {
                SoftActionChip(
                    icon = AppIcons.Info,
                    contentDescription = stringResource(R.string.analytics_cd_about),
                    onClick = onAbout,
                )
                SoftActionChip(
                    icon = AppIcons.EditNote,
                    contentDescription = stringResource(R.string.analytics_cd_feedback),
                    onClick = onImprove,
                )
                SoftActionChip(
                    icon = AppIcons.Share,
                    contentDescription = stringResource(R.string.analytics_export_cd),
                    onClick = { showShareDialog = true },
                )
            }
        },
    ) { padding ->
        AnalyticsScreenBody(
            padding = if (embedded) PaddingValues(0.dp) else padding,
            uiState = uiState,
            viewModel = viewModel,
            onLoadClick = onLoadClick,
        )
    }

    if (showShareDialog) {
        AnalyticsShareDialog(
            givenName = uiState.ownerGivenName,
            familyName = uiState.ownerFamilyName,
            onDismiss = { showShareDialog = false },
            onPick = { format, given, family ->
                showShareDialog = false
                viewModel.shareAnalytics(format, given, family, periodLabel)
            },
        )
    }
}

@Composable
private fun AnalyticsScreenBody(
    padding: PaddingValues,
    uiState: AnalyticsUiState,
    viewModel: AnalyticsViewModel,
    onLoadClick: (String) -> Unit,
) {
    val tc = LocalTruckColors.current
    val view = uiState.view
    BentoGlassScreenBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (uiState.isLoading) {
                AnalyticsSkeleton(modifier = Modifier.fillMaxSize().align(Alignment.Center))
            } else if (view == null) {
                ScreenLoadError(onRetry = viewModel::refresh, modifier = Modifier.fillMaxSize())
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .focusAfterNavigate(key = "analytics", enabled = !uiState.isLoading)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = adaptiveHorizontalPadding(), vertical = 8.dp)
                        .navigationBarsPadding()
                        // Wide tablets: cards stay in a centered column instead of 1280 dp rows (8#8).
                        .centeredContentWidth(TabletDashboardMaxWidth),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    var yearMenu by remember { mutableStateOf(false) }
                    Box {
                        ExpensePeriodBar(
                            filter = ExpenseFilter(kind = uiState.kind, offset = uiState.offset),
                            window = view.window,
                            onSelect = viewModel::selectPeriod,
                            onStep = viewModel::stepPeriod,
                            kinds = NUMBERS_PERIODS,
                            onTitleClick = { yearMenu = uiState.years.isNotEmpty() },
                        )
                        OriginAnchoredMenu(expanded = yearMenu, onDismissRequest = { yearMenu = false }) {
                            uiState.years.forEach { year ->
                                DropdownMenuItem(
                                    text = { Text(year.toString()) },
                                    onClick = {
                                        yearMenu = false
                                        viewModel.jumpToYear(year)
                                    },
                                )
                            }
                        }
                    }
                    val playEntrance = rememberEntranceWindow(uiState.kind)
                    if (view.isEmpty) {
                        MyNumbersEmptyCard()
                    } else {
                        Box(Modifier.staggeredEntrance(0, playEntrance)) {
                            AnalyticsCardsGrid(view, uiState, viewModel, onLoadClick)
                        }
                    }
                    uiState.error?.let { err ->
                        Text(
                            text = err,
                            color = tc.AccentExpense,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}
