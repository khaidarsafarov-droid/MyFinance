package com.truckerload.presentation.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.filter.LoadFilter
import com.truckerload.domain.filter.LoadFilterUseCase
import com.truckerload.domain.model.Load
import com.truckerload.presentation.components.HomePeriodFilterDropdown
import com.truckerload.presentation.components.PeriodFilterStyle
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.presentation.utils.adaptiveHorizontalPadding
import com.truckerload.presentation.utils.useWideTabletSidebar

/**
 * Soft-UI tablet journal dashboard (hero + stats + recent loads + weekly goal).
 * No Telegram promo banner — sync stays in Settings.
 */
@Composable
internal fun TabletHomeDashboard(
    paddingValues: PaddingValues,
    uiState: HomeUiState,
    periodSummary: HomeListItem.FilteredSectionHeader?,
    totals: LoadFilterUseCase.Totals,
    recentLoads: List<Load>,
    viewModel: HomeViewModel,
    onLoadClick: (String) -> Unit,
    onAddLoad: () -> Unit,
    onOpenWeeklyGoal: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenMonthPicker: () -> Unit,
    onSharePeriod: () -> Unit = {},
    weeklyGoal: Double = 0.0,
) {
    val tc = LocalTruckColors.current
    val periodLabel = periodSummary?.label
        ?: stringResource(R.string.home_filter_this_week)
    val gross = MoneyFormat.formatCurrency(totals.totalRate)
    val milesLabel = MoneyFormat.formatMiles(totals.totalMiles)
    val rpmLabel = if (totals.totalMiles > 0) {
        MoneyFormat.formatRpmShort(totals.avgRpm)
    } else {
        "—"
    }
    val wide = useWideTabletSidebar()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val goalProgress = if (weeklyGoal > 0) {
        (totals.totalRate.cents / 100.0 / weeklyGoal).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }

    val pagePad = adaptiveHorizontalPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues),
        contentPadding = PaddingValues(start = pagePad, end = pagePad, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "tablet_header", contentType = "header") {
            if (wide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.nav_logbook),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = tc.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    HomePeriodShareButton(onClick = onSharePeriod)
                    Box(modifier = Modifier.widthIn(min = 200.dp, max = 360.dp)) {
                        HomeJournalSearchField(
                            viewModel = viewModel,
                            placeholder = stringResource(R.string.tablet_home_search_hint),
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.nav_logbook),
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = tc.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        HomePeriodShareButton(onClick = onSharePeriod)
                    }
                    HomeJournalSearchField(
                        viewModel = viewModel,
                        placeholder = stringResource(R.string.tablet_home_search_hint),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item(key = "tablet_hero", contentType = "summary") {
            SoftHeroCard(
                periodLabel = periodLabel,
                gross = gross,
                miles = milesLabel,
                rpm = rpmLabel,
                filterContent = {
                    HomePeriodFilterDropdown(
                        currentFilter = uiState.filter,
                        selectedYear = uiState.selectedYear,
                        selectedDateLabel = uiState.selectedDateLabel,
                        selectedWeekLabel = uiState.selectedWeekLabel,
                        selectedMonthLabel = uiState.selectedMonthLabel,
                        onFilterSelected = viewModel::setFilter,
                        onOpenCalendar = onOpenCalendar,
                        onOpenMonthPicker = onOpenMonthPicker,
                        style = PeriodFilterStyle.HeroPill,
                    )
                },
            )
        }

        item(key = "tablet_add_load", contentType = "actions") {
            SoftAddLoadButton(onAddLoad = onAddLoad)
        }

        item(key = "tablet_stats", contentType = "summary") {
            TabletStatsGrid(
                loadCount = totals.loadCount.toString(),
                miles = MoneyFormat.formatDistanceNumber(totals.totalMiles),
                rpm = rpmLabel,
                gross = gross,
                compact = !wide,
            )
        }

        item(key = "tablet_panels", contentType = "load") {
            if (wide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    SoftRecentCard(
                        modifier = Modifier.weight(1.35f),
                        loads = recentLoads.take(6),
                        onLoadClick = onLoadClick,
                    )
                    SoftGoalCard(
                        modifier = Modifier.weight(1f),
                        weeklyGoal = weeklyGoal,
                        currentGross = totals.totalRate.cents / 100.0,
                        progress = goalProgress,
                        onOpenWeeklyGoal = onOpenWeeklyGoal,
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    SoftRecentCard(
                        modifier = Modifier.fillMaxWidth(),
                        loads = recentLoads.take(6),
                        onLoadClick = onLoadClick,
                    )
                    SoftGoalCard(
                        modifier = Modifier.fillMaxWidth(),
                        weeklyGoal = weeklyGoal,
                        currentGross = totals.totalRate.cents / 100.0,
                        progress = goalProgress,
                        onOpenWeeklyGoal = onOpenWeeklyGoal,
                    )
                }
            }
        }

        if (recentLoads.isEmpty()) {
            item(key = "tablet_empty_hint", contentType = "empty") {
                HomeJournalEmptyContent(
                    filter = uiState.filter,
                    searchQuery = searchQuery,
                    onAddLoad = onAddLoad,
                    onClearSearch = {
                        viewModel.setSearchQuery("")
                        viewModel.setSearchExpanded(false)
                    },
                    onResetFilter = {
                        viewModel.setSearchQuery("")
                        viewModel.setSearchExpanded(false)
                        viewModel.setFilter(LoadFilter.THIS_WEEK)
                    },
                )
            }
        }
    }
}
