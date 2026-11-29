package com.truckerload.presentation.screens.home

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import com.truckerload.R
import com.truckerload.data.preferences.RpmThresholds
import com.truckerload.domain.filter.LoadFilter
import com.truckerload.domain.model.Load
import com.truckerload.presentation.components.HomePeriodFilterDropdown
import com.truckerload.presentation.components.OneUiLargeTitleHeader
import com.truckerload.presentation.components.StatsCardSkeleton
import com.truckerload.presentation.components.rememberLoadCards
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.screens.privacy.PrivacyTrustBadge
import com.truckerload.presentation.theme.BentoGlassScreenBackground
import com.truckerload.presentation.theme.LocalReduceMotion
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.UiDimens
import com.truckerload.presentation.utils.adaptiveLoadColumns
import com.truckerload.utils.AppTime
import java.util.Calendar
import com.truckerload.presentation.components.TlTextButton as TextButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreenContent(
    paddingValues: PaddingValues,
    uiState: HomeUiState,
    listItems: List<HomeListItem>,
    periodSummary: HomeListItem.FilteredSectionHeader?,
    rpmThresholds: RpmThresholds,
    viewModel: HomeViewModel,
    filteredLoads: List<Load>,
    useRoomPaging: Boolean,
    pagedLoads: LazyPagingItems<Load>?,
    onLoadClick: (String) -> Unit,
    context: Context,
    onOpenCalendar: () -> Unit,
    onLoadCamera: (loadId: String, tripId: String, loadDate: String) -> Unit,
    onLoadScan: (loadId: String, tripId: String, loadDate: String) -> Unit,
    onAddLoad: () -> Unit = {},
    onOpenWeeklyGoal: () -> Unit = {},
    onAddDiesel: () -> Unit = {},
    onOpenDiesel: () -> Unit = onAddDiesel,
    onOpenPaycheck: () -> Unit = {},
    onOpenExpense: () -> Unit = {},
    onOpenScanner: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    periodTotals: com.truckerload.domain.filter.LoadFilterUseCase.Totals? = null,
    onOpenPrivacy: () -> Unit = {},
    onSharePeriod: () -> Unit = {},
    weeklyGoal: Double = 0.0,
    profileComplete: Boolean = true,
    totalLoadCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    val tc = LocalTruckColors.current
    val paging = if (useRoomPaging) pagedLoads else null
    var showMonthPicker by remember { mutableStateOf(false) }
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val swipeSettleGeneration by viewModel.swipeSettleGeneration.collectAsStateWithLifecycle()
    val deleteError by viewModel.deleteError.collectAsStateWithLifecycle()
    val tabletChrome = com.truckerload.presentation.utils.useNavigationRail()
    LaunchedEffect(deleteError) {
        val msg = deleteError ?: return@LaunchedEffect
        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
        viewModel.clearDeleteError()
    }

    fun onRefresh() {
        // Do not call pagedLoads.refresh() — a paging refresh can drop itemCount to 0
        // and flash the empty journal. Room flows already update when data changes.
        viewModel.refreshHome()
    }

    if (showMonthPicker) {
        val cal = java.util.Calendar.getInstance()
        val initialYear = uiState.selectedMonthYear
            ?: cal.get(java.util.Calendar.YEAR)
        val initialMonth = uiState.selectedMonth
            ?: (cal.get(java.util.Calendar.MONTH) + 1)
        HomeMonthWeekPickerDialog(
            initialYear = initialYear,
            initialMonth = initialMonth,
            availableYears = viewModel.availableYears(),
            selectedWeekStart = uiState.selectedWeekStart.takeIf {
                uiState.filter == LoadFilter.CALENDAR_WEEK && uiState.selectedMonth != null
            },
            onSelectMonth = { year, month -> viewModel.selectMonth(year, month) },
            onSelectWeek = { year, month, weekNumber, weekYear ->
                viewModel.selectMonthWeek(year, month, weekNumber, weekYear)
            },
            onDismiss = { showMonthPicker = false },
        )
    }

    if (tabletChrome) {
        val totals = periodTotals ?: periodSummary?.totals
            ?: com.truckerload.domain.filter.LoadFilterUseCase.Totals(0, com.truckerload.domain.money.Money.ZERO, 0.0)
        val tabletRecentLoads = if (paging != null) {
            (0 until minOf(paging.itemCount, 6)).mapNotNull { index -> paging[index] }
        } else {
            filteredLoads
        }
        BentoGlassScreenBackground(modifier = modifier) {
            val tabletPullState = rememberPullToRefreshState()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pullToRefresh(
                        isRefreshing = isRefreshing,
                        state = tabletPullState,
                        onRefresh = { onRefresh() },
                    ),
            ) {
                TabletHomeDashboard(
                    paddingValues = paddingValues,
                    uiState = uiState,
                    periodSummary = periodSummary,
                    totals = totals,
                    recentLoads = tabletRecentLoads,
                    viewModel = viewModel,
                    onLoadClick = onLoadClick,
                    onAddLoad = onAddLoad,
                    onOpenWeeklyGoal = onOpenWeeklyGoal,
                    onOpenCalendar = onOpenCalendar,
                    onOpenMonthPicker = { showMonthPicker = true },
                    onSharePeriod = onSharePeriod,
                    weeklyGoal = weeklyGoal,
                )
                PullToRefreshDefaults.Indicator(
                    modifier = Modifier.align(Alignment.TopCenter),
                    isRefreshing = isRefreshing,
                    state = tabletPullState,
                )
            }
        }
        return
    }

    val pullRefreshState = rememberPullToRefreshState()
    val listState = rememberLazyListState()
    // Only accept pull-to-refresh at the absolute top. Otherwise residual fling
    // velocity near the top is eaten by PTR and the list "spins" before settling.
    val pullToRefreshEnabled by remember {
        derivedStateOf { !listState.canScrollBackward }
    }
    val loadColumns = adaptiveLoadColumns()
    val reduceMotion = LocalReduceMotion.current
    val gridRows = remember(listItems, loadColumns) {
        buildHomeGridRows(listItems, loadColumns)
    }

    BentoGlassScreenBackground(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pullToRefresh(
                    isRefreshing = isRefreshing,
                    state = pullRefreshState,
                    enabled = pullToRefreshEnabled,
                    onRefresh = { onRefresh() },
                ),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentPadding = PaddingValues(start = 0.dp, top = 0.dp, end = 0.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "search", contentType = "search") {
                    Column {
                        if (tabletChrome) {
                            PrivacyTrustBadge(
                                onClick = onOpenPrivacy,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                        HomeJournalSearchField(
                            viewModel = viewModel,
                            placeholder = stringResource(R.string.home_search_hint),
                            visibleWhenBlank = uiState.isSearchExpanded,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }

                periodSummary?.let { summary ->
                    item(key = "period_summary_${summary.label}", contentType = "summary") {
                        PeriodSummarySection(
                            header = summary,
                            currentFilter = uiState.filter,
                            weeklyGoal = weeklyGoal,
                            onOpenWeeklyGoal = onOpenWeeklyGoal,
                        )
                    }
                }

                item(key = "quick_actions", contentType = "actions") {
                    HomeQuickActionRow(
                        onDiesel = onOpenDiesel,
                        onPaycheck = onOpenPaycheck,
                        onExpense = onOpenExpense,
                        onScanner = onOpenScanner,
                    )
                }

                item(key = "newcomer_next", contentType = "header") {
                    HomeUxMotivators(
                        onAddLoad = onAddLoad,
                        onWeeklyGoal = onOpenWeeklyGoal,
                        onAddDiesel = onAddDiesel,
                        onOpenProfile = onOpenProfile,
                        totalLoadCount = totalLoadCount,
                        profileComplete = profileComplete,
                        weeklyGoal = weeklyGoal,
                    )
                }

                val hasLoads = (paging != null && paging.itemCount > 0) ||
                    (paging == null && listItems.isNotEmpty())
                val showRecentHeader = hasLoads || periodSummary != null
                if (periodSummary == null) {
                    item(key = "period_filter", contentType = "filter") {
                        HomePeriodFilterDropdown(
                            currentFilter = uiState.filter,
                            selectedYear = uiState.selectedYear,
                            selectedDateLabel = uiState.selectedDateLabel,
                            selectedWeekLabel = uiState.selectedWeekLabel,
                            selectedMonthLabel = uiState.selectedMonthLabel,
                            onFilterSelected = viewModel::setFilter,
                            onOpenCalendar = onOpenCalendar,
                            onOpenMonthPicker = { showMonthPicker = true },
                            onSelectAllLoads = viewModel::selectAllLoads,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                }

                if (showRecentHeader) {
                    item(key = "recent_header", contentType = "header") {
                        HomeRecentHeader(
                            uiState = uiState,
                            showFilter = periodSummary != null,
                            onFilterSelected = viewModel::setFilter,
                            onOpenCalendar = onOpenCalendar,
                            onOpenMonthPicker = { showMonthPicker = true },
                            onSelectAllLoads = viewModel::selectAllLoads,
                        )
                    }
                }

                val visibleItemCount = paging?.itemCount ?: listItems.size
                val pagingRefreshLoading = paging != null &&
                    paging.loadState.refresh is LoadState.Loading
                if (HomeRefreshPolicy.shouldShowEmptyJournal(visibleItemCount, pagingRefreshLoading)) {
                    item(key = "empty_${uiState.filter}", contentType = "empty") {
                        HomeEmptyJournal(
                            title = when (uiState.filter) {
                                LoadFilter.ALL -> stringResource(R.string.home_empty_all_title)
                                LoadFilter.CALENDAR_WEEK -> stringResource(R.string.home_empty_calendar_week)
                                LoadFilter.CALENDAR_DATE -> stringResource(R.string.home_empty_calendar_date)
                                LoadFilter.YESTERDAY -> stringResource(R.string.home_empty_yesterday)
                                LoadFilter.THIS_WEEK -> stringResource(R.string.home_empty_this_week)
                                LoadFilter.LAST_WEEK -> stringResource(R.string.home_empty_last_week)
                                LoadFilter.THIS_MONTH -> stringResource(R.string.home_empty_this_month)
                                LoadFilter.DISPUTE -> stringResource(R.string.home_empty_dispute)
                            },
                            body = if (uiState.filter == LoadFilter.THIS_WEEK || uiState.filter == LoadFilter.ALL) {
                                stringResource(R.string.ux_home_empty_reciprocity)
                            } else {
                                stringResource(R.string.home_empty_filtered_body)
                            },
                            ctaLabel = stringResource(
                                if (uiState.filter == LoadFilter.ALL || uiState.filter == LoadFilter.THIS_WEEK) {
                                    R.string.empty_add_first_load
                                } else {
                                    R.string.home_empty_cta
                                },
                            ),
                            onCta = onAddLoad,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                } else if (paging != null) {
                    val rowCount = pagedLoadRowCount(paging.itemCount, loadColumns)
                    items(
                        count = rowCount,
                        key = { rowIndex ->
                            pagedLoadRowKey(
                                rowIndex = rowIndex,
                                columns = loadColumns,
                                itemCount = paging.itemCount,
                                peekId = { index -> paging.peek(index)?.id },
                            )
                        },
                        contentType = { "load" },
                    ) { rowIndex ->
                        val start = rowIndex * loadColumns
                        val rowLoads = (0 until loadColumns).mapNotNull { offset ->
                            paging[start + offset]
                        }
                        if (rowLoads.isEmpty()) return@items
                        HomeLoadCardRow(
                            cards = rememberLoadCards(rowLoads, rpmThresholds),
                            columns = loadColumns,
                            settleKey = swipeSettleGeneration,
                            onLoadClick = onLoadClick,
                            onDelete = { id -> viewModel.requestDeleteLoad(id) },
                            onLoadCamera = onLoadCamera,
                            onLoadScan = onLoadScan,
                            modifier = if (reduceMotion) Modifier else Modifier.animateItem(),
                        )
                    }
                } else {
                    itemsIndexed(
                        items = gridRows,
                        key = { _, row ->
                            when (row) {
                                is HomeGridRow.FullWidth -> when (val item = row.item) {
                                    is HomeListItem.YearHeader -> "year_${item.section.year}"

                                    is HomeListItem.MonthHeader ->
                                        "month_${item.section.year}_${item.section.month}"

                                    is HomeListItem.FilteredSectionHeader -> "filtered_${item.label}"

                                    is HomeListItem.LoadItem -> "load_${item.load.id}"
                                }

                                is HomeGridRow.Loads ->
                                    "loads_${row.loads.joinToString("_") { it.id }}"
                            }
                        },
                        contentType = { _, row ->
                            when (row) {
                                is HomeGridRow.Loads -> "load"

                                is HomeGridRow.FullWidth -> when (row.item) {
                                    is HomeListItem.LoadItem -> "load"
                                    is HomeListItem.FilteredSectionHeader -> "summary"
                                    else -> "header"
                                }
                            }
                        },
                    ) { _, row ->
                        when (row) {
                            is HomeGridRow.FullWidth -> when (val item = row.item) {
                                is HomeListItem.YearHeader -> YearSectionHeader(section = item.section)

                                is HomeListItem.MonthHeader -> MonthSectionHeader(section = item.section)

                                is HomeListItem.FilteredSectionHeader -> Unit

                                is HomeListItem.LoadItem -> HomeLoadCardRow(
                                    cards = rememberLoadCards(listOf(item.load), rpmThresholds),
                                    columns = 1,
                                    settleKey = swipeSettleGeneration,
                                    onLoadClick = onLoadClick,
                                    onDelete = { id -> viewModel.requestDeleteLoad(id) },
                                    onLoadCamera = onLoadCamera,
                                    onLoadScan = onLoadScan,
                                    modifier = if (reduceMotion) Modifier else Modifier.animateItem(),
                                )
                            }

                            is HomeGridRow.Loads -> HomeLoadCardRow(
                                cards = rememberLoadCards(row.loads, rpmThresholds),
                                columns = loadColumns,
                                settleKey = swipeSettleGeneration,
                                onLoadClick = onLoadClick,
                                onDelete = { id -> viewModel.requestDeleteLoad(id) },
                                onLoadCamera = onLoadCamera,
                                onLoadScan = onLoadScan,
                                modifier = if (reduceMotion) Modifier else Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
            PullToRefreshDefaults.Indicator(
                modifier = Modifier.align(Alignment.TopCenter),
                isRefreshing = isRefreshing,
                state = pullRefreshState,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreenTopBar(
    welcomeName: String,
    weekLabel: String,
    filter: LoadFilter,
    openDrawer: () -> Unit,
    onSearchToggle: () -> Unit,
    onOpenPrivacy: () -> Unit = {},
    onAvatar: () -> Unit = {},
    onShare: () -> Unit = {},
) {
    val hour = AppTime.calendar().get(Calendar.HOUR_OF_DAY)
    val greeting = if (welcomeName.isBlank()) {
        stringResource(
            when {
                hour < 12 -> R.string.home_greeting_morning_plain
                hour < 17 -> R.string.home_greeting_afternoon_plain
                else -> R.string.home_greeting_evening_plain
            },
        )
    } else {
        stringResource(
            when {
                hour < 12 -> R.string.home_greeting_morning
                hour < 17 -> R.string.home_greeting_afternoon
                else -> R.string.home_greeting_evening
            },
            welcomeName,
        )
    }
    val subtitle = weekLabel
        .takeIf { it.isNotBlank() && filter != LoadFilter.THIS_WEEK }
        ?.let { "$greeting · $it" }
        ?: greeting
    Column {
        OneUiLargeTitleHeader(
            title = stringResource(R.string.home_brand_title),
            subtitle = subtitle,
            navigationIcon = {
                IconButton(onClick = openDrawer) {
                    Icon(
                        AppIcons.Menu,
                        contentDescription = stringResource(R.string.common_menu),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = onSearchToggle,
                    modifier = Modifier.size(UiDimens.ToolbarTouchTarget),
                ) {
                    Icon(
                        AppIcons.Search,
                        contentDescription = stringResource(R.string.home_cd_search),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                HomePeriodShareButton(onClick = onShare)
                HomeAvatarButton(name = welcomeName, onClick = onAvatar)
            },
        )
        PrivacyTrustBadge(
            onClick = onOpenPrivacy,
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
        )
    }
}

@Composable
private fun HomeAvatarButton(name: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val initials = name.trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .map { it.first().uppercaseChar() }
        .joinToString("")
    val profileLabel = stringResource(R.string.nav_profile)
    Box(
        modifier = Modifier
            .padding(end = 12.dp)
            .size(UiDimens.TouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = profileLabel },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape),
            shape = CircleShape,
            color = cs.primaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (initials.isEmpty()) {
                    Icon(
                        AppIcons.Person,
                        contentDescription = null,
                        tint = cs.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = cs.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
internal fun HomeInitialLoadingOverlay() {
    val tc = LocalTruckColors.current
    Box(
        modifier = Modifier.fillMaxSize().background(tc.Background.copy(alpha = 0.7f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            repeat(3) { index ->
                StatsCardSkeleton(modifier = Modifier.fillMaxWidth())
                if (index < 2) {
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
