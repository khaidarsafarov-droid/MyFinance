package com.truckerload.presentation.screens.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import com.truckerload.R
import com.truckerload.domain.filter.LoadFilter
import com.truckerload.presentation.components.AuthStatusBanner
import com.truckerload.presentation.components.LocalOpenDrawer
import com.truckerload.presentation.components.LocalShareHighlightLoadIds
import com.truckerload.presentation.connectivity.ConnectivityObserver
import com.truckerload.presentation.connectivity.ConnectivityStatus
import com.truckerload.presentation.di.DriverIdentityViewModel
import com.truckerload.presentation.di.HomeJournalStatsViewModel
import com.truckerload.presentation.di.WeeklyProfitGoalViewModel
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.premium.Day7SurveyBanner
import com.truckerload.presentation.screens.settings.RpmThresholdsViewModel
import com.truckerload.presentation.theme.BentoGlassTheme
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.addLoadSharedBounds
import com.truckerload.presentation.theme.pressScale
import com.truckerload.presentation.theme.rememberMinVisible
import com.truckerload.share.ShareImportBus
import com.truckerload.share.ShareImportCopy
import com.truckerload.share.ShareImportUndo
import com.truckerload.share.ShareNoticeKind
import com.truckerload.widget.WidgetDeepLink
import kotlinx.coroutines.delay

@Suppress("UnusedParameter", "LongMethod")
@Composable
fun HomeScreen(
    onLoadClick: (String) -> Unit,
    onAddLoad: () -> Unit,
    onStats: () -> Unit,
    onWeeklyGoal: () -> Unit = onStats,
    onSettings: () -> Unit = {},
    onAddDiesel: () -> Unit = {},
    onOpenDiesel: () -> Unit = onAddDiesel,
    onOpenPaycheck: () -> Unit = {},
    onOpenExpense: () -> Unit = {},
    onOpenScanner: () -> Unit = {},
    onAvatar: () -> Unit = {},
    onLoadCamera: (loadId: String, tripId: String, loadDate: String) -> Unit = { _, _, _ -> },
    onLoadScan: (loadId: String, tripId: String, loadDate: String) -> Unit = { _, _, _ -> },
    onOpenPrivacy: () -> Unit = {},
    onOpenPaywall: () -> Unit = {},
) {
    val tc = LocalTruckColors.current
    val identity: DriverIdentityViewModel = hiltViewModel()
    val socialProfile by identity.socialProfile.collectAsStateWithLifecycle()
    val userProfile by identity.profile.collectAsStateWithLifecycle()
    val profileComplete by identity.setupComplete.collectAsStateWithLifecycle()
    val goalVm: WeeklyProfitGoalViewModel = hiltViewModel()
    val weeklyGoal by goalVm.goalAmount.collectAsStateWithLifecycle()
    val journalStats: HomeJournalStatsViewModel = hiltViewModel()
    val totalLoadCount by journalStats.totalStats.collectAsStateWithLifecycle()
    val hasDiesel by journalStats.hasDiesel.collectAsStateWithLifecycle()
    val weekNetVm: HomeWeekNetViewModel = hiltViewModel()
    val weekNetCents by weekNetVm.weekNetCents.collectAsStateWithLifecycle()
    val defaultDriverName = stringResource(R.string.default_driver_name)
    val welcomeName = remember(socialProfile, userProfile, defaultDriverName) {
        socialProfile?.displayName
            ?.takeIf { it.isNotBlank() && it !in setOf(defaultDriverName, "Driver", "User") }
            ?: userProfile?.displayName
                ?.takeIf { it.isNotBlank() && it != userProfile?.email }
            ?: ""
    }
    val context = LocalContext.current
    val openDrawer = LocalOpenDrawer.current
    val viewModel: HomeViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val debouncedSearchQuery by viewModel.debouncedSearchQuery.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filteredResult by viewModel.filteredLoadsAndTotals.collectAsStateWithLifecycle()
    val isInitialLoading by viewModel.isInitialLoading.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val undoDeleteId by viewModel.undoDeleteLoadId.collectAsStateWithLifecycle()
    val shareNotice by ShareImportBus.notice.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val connectivity by remember(context) {
        ConnectivityObserver.observe(context)
    }.collectAsStateWithLifecycle(initialValue = ConnectivityStatus.Online)
    val filteredLoads = filteredResult.loads
    val totals = filteredResult.totals
    val useRoomPaging = viewModel.usesRoomPaging(uiState.filter, uiState.selectedYear) ||
        debouncedSearchQuery.isNotBlank()
    val pagedLoads = if (useRoomPaging) {
        viewModel.roomPagedLoads.collectAsLazyPagingItems()
    } else {
        null
    }
    val pagingRefresh = pagedLoads?.loadState?.refresh
    val pagingCount = pagedLoads?.itemCount ?: 0
    val pagingAppendEnd = pagedLoads?.loadState?.append?.endOfPaginationReached == true
    LaunchedEffect(useRoomPaging, pagingRefresh, pagingCount, pagingAppendEnd) {
        val refresh = pagingRefresh ?: return@LaunchedEffect
        if (!useRoomPaging) return@LaunchedEffect
        if (HomeInitialLoadGate.pagingRefreshSettled(refresh, pagingCount, pagingAppendEnd)) {
            viewModel.onRoomPagingInitialSettled()
        }
    }
    val listItems = remember(
        uiState.filter,
        uiState.selectedYear,
        uiState.selectedDateLabel,
        uiState.selectedWeekLabel,
        filteredLoads,
        totals,
    ) {
        viewModel.flattenedListItems(filteredLoads, totals)
    }
    val periodSummary = remember(
        uiState.filter,
        uiState.selectedYear,
        uiState.selectedDate,
        uiState.selectedWeekStart,
        uiState.selectedWeekEnd,
        uiState.selectedDateLabel,
        uiState.selectedWeekLabel,
        uiState.selectedMonth,
        uiState.selectedMonthYear,
        uiState.selectedMonthLabel,
        totals.loadCount,
        totals.totalRate,
        totals.totalMiles,
    ) {
        viewModel.periodSummaryHeader(totals)
    }
    val rpmThresholds by hiltViewModel<RpmThresholdsViewModel>().thresholds.collectAsStateWithLifecycle()
    var showCalendar by remember { mutableStateOf(false) }
    val cal = remember { java.util.Calendar.getInstance() }
    var calendarYear by remember { mutableStateOf(cal.get(java.util.Calendar.YEAR)) }
    var calendarMonth by remember { mutableStateOf(cal.get(java.util.Calendar.MONTH) + 1) }

    fun openCalendarDialog() {
        val anchor = uiState.selectedDate
            ?.let { runCatching { java.time.LocalDate.parse(it.take(10)) }.getOrNull() }
            ?: java.time.LocalDate.now()
        calendarYear = anchor.year
        calendarMonth = anchor.monthValue
        showCalendar = true
    }

    if (showCalendar) {
        HomeCalendarDialog(
            viewModel = viewModel,
            calendarYear = calendarYear,
            calendarMonth = calendarMonth,
            selectedDate = uiState.selectedDate,
            onYearMonthChange = { y, m ->
                calendarYear = y
                calendarMonth = m
            },
            onDateSelect = { date ->
                viewModel.selectDate(date)
                showCalendar = false
            },
            onWeekSelect = { start, end, label ->
                viewModel.selectWeek(start, end, label)
                showCalendar = false
            },
            onDismiss = { showCalendar = false },
            onRangeSelect = { start, end, label ->
                viewModel.selectDateRange(start, end, label)
                showCalendar = false
            },
        )
    }

    LaunchedEffect(Unit) {
        if (WidgetDeepLink.consumeOpenJournalThisWeek(context)) {
            viewModel.setFilter(LoadFilter.THIS_WEEK)
        }
    }

    val deleteError by viewModel.deleteError.collectAsStateWithLifecycle()
    val retryLabel = stringResource(R.string.common_retry)
    LaunchedEffect(deleteError) {
        val msg = deleteError ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = retryLabel,
            duration = SnackbarDuration.Long,
        )
        viewModel.clearDeleteError()
        if (result == SnackbarResult.ActionPerformed) viewModel.retryDeleteLoad()
    }

    val undoLabel = stringResource(R.string.common_undo)
    val deletedLabel = stringResource(R.string.home_load_deleted_snackbar)
    LaunchedEffect(undoDeleteId) {
        val targetId = undoDeleteId ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = deletedLabel,
            actionLabel = undoLabel,
            duration = SnackbarDuration.Long,
            withDismissAction = true,
        )
        if (result == SnackbarResult.ActionPerformed) {
            viewModel.undoDeleteLoad()
        } else {
            viewModel.confirmDeleteLoad(targetId)
        }
    }

    LaunchedEffect(shareNotice?.token) {
        val current = shareNotice ?: return@LaunchedEffect
        viewModel.setFilter(LoadFilter.ALL)
        if (current.kind == ShareNoticeKind.ADDED) {
            val result = snackbarHostState.showSnackbar(
                message = ShareImportCopy.snackbar(context, current),
                actionLabel = undoLabel,
                duration = SnackbarDuration.Long,
                withDismissAction = true,
            )
            if (result == SnackbarResult.ActionPerformed) {
                ShareImportUndo.undo(context, current)
            }
        } else {
            delay(6_000)
        }
        ShareImportBus.clear(current)
    }

    val tabletChrome = com.truckerload.presentation.utils.useNavigationRail()
    // System Back closes an open journal search (and clears its text) instead of leaving the app.
    // On phones the field shows while expanded or while it still holds text; on tablets it is always shown.
    val searchOpen =
        if (tabletChrome) searchQuery.isNotBlank() else uiState.isSearchExpanded || searchQuery.isNotBlank()
    BackHandler(enabled = searchOpen) {
        viewModel.setSearchQuery("")
        viewModel.setSearchExpanded(false)
    }
    val homeListScrolled = remember { mutableStateOf(false) }
    val onSharePeriod = rememberHomePeriodShare(uiState, welcomeName)
    val highlightedLoadIds = shareNotice?.loads?.map { it.loadId }?.toSet().orEmpty()

    CompositionLocalProvider(
        LocalShareHighlightLoadIds provides highlightedLoadIds,
        LocalHomeWeekNetCents provides weekNetCents,
    ) {
        Scaffold(
            containerColor = BentoGlassTheme.ScreenBackground,
            topBar = {
                if (!tabletChrome) {
                    HomeScreenTopBar(
                        openDrawer = openDrawer,
                        onSearchToggle = { viewModel.setSearchExpanded(!uiState.isSearchExpanded) },
                        onOpenPrivacy = onOpenPrivacy,
                        onShare = onSharePeriod,
                    )
                }
            },
            floatingActionButton = {
                if (!tabletChrome && totalLoadCount.totalLoads > 0) {
                    ExtendedFloatingActionButton(
                        expanded = !homeListScrolled.value,
                        onClick = onAddLoad,
                        modifier = Modifier
                            .addLoadSharedBounds()
                            .pressScale(),
                        shape = RoundedCornerShape(28.dp),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        icon = { Icon(AppIcons.Add, contentDescription = null) },
                        text = { Text(stringResource(R.string.home_add_load_button)) },
                    )
                }
            },
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = tc.CardBackground,
                        contentColor = tc.TextPrimary,
                        actionColor = tc.AccentPrimary,
                    )
                }
            },
            content = { paddingValues ->
                val topInset = paddingValues.calculateTopPadding()
                val bottomInset = paddingValues.calculateBottomPadding()
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topInset),
                    ) {
                        if (connectivity == ConnectivityStatus.Offline) {
                            Text(
                                text = stringResource(R.string.connectivity_offline_banner),
                                color = tc.TextPrimary,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(tc.TextSecondary.copy(alpha = 0.16f))
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        AuthStatusBanner()
                        Day7SurveyBanner(onWantMore = onOpenPaywall)
                        HomeScreenContent(
                            paddingValues = PaddingValues(bottom = bottomInset),
                            uiState = uiState,
                            listItems = listItems,
                            periodSummary = periodSummary,
                            rpmThresholds = rpmThresholds,
                            viewModel = viewModel,
                            filteredLoads = filteredLoads,
                            useRoomPaging = useRoomPaging,
                            pagedLoads = pagedLoads,
                            onLoadClick = onLoadClick,
                            onOpenCalendar = { openCalendarDialog() },
                            onLoadCamera = onLoadCamera,
                            onLoadScan = onLoadScan,
                            onAddLoad = onAddLoad,
                            onOpenWeeklyGoal = onWeeklyGoal,
                            onSaveWeeklyGoal = { amount -> goalVm.saveGoal(amount) },
                            onAddDiesel = onAddDiesel,
                            onOpenDiesel = onOpenDiesel,
                            onOpenPaycheck = onOpenPaycheck,
                            onOpenExpense = onOpenExpense,
                            onOpenScanner = onOpenScanner,
                            onOpenProfile = onSettings,
                            periodTotals = totals,
                            onOpenPrivacy = onOpenPrivacy,
                            onSharePeriod = onSharePeriod,
                            weeklyGoal = weeklyGoal,
                            profileComplete = profileComplete,
                            totalLoadCount = totalLoadCount.totalLoads,
                            onListScrolled = { homeListScrolled.value = it },
                            hasDiesel = hasDiesel,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    val showSkeleton = rememberMinVisible(
                        HomeRefreshPolicy.shouldShowInitialOverlay(isInitialLoading, isRefreshing),
                    )
                    if (showSkeleton) {
                        HomeInitialLoadingOverlay()
                    }
                }
            },
        )
    }
}
