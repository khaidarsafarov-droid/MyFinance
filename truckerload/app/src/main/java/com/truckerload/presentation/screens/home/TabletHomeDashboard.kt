@file:Suppress("ktlint")

package com.truckerload.presentation.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.LazyPagingItems
import com.truckerload.R
import com.truckerload.domain.filter.LoadFilter
import com.truckerload.domain.filter.LoadFilterUseCase
import com.truckerload.domain.model.Load
import com.truckerload.presentation.components.HomePeriodFilterDropdown
import com.truckerload.presentation.components.PeriodFilterStyle
import com.truckerload.presentation.components.rememberLoadCards
import com.truckerload.presentation.screens.settings.RpmThresholdsViewModel
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.presentation.utils.adaptiveHorizontalPadding
import com.truckerload.presentation.utils.useWideTabletSidebar

internal const val TABLET_HOME_PREVIEW_LOADS = 6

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
    pagedLoads: LazyPagingItems<Load>? = null,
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
    val sidebarWide = useWideTabletSidebar()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val thisWeekGross by viewModel.thisWeekGross.collectAsStateWithLifecycle()
    val thisWeekDollars = thisWeekGross.cents / 100.0
    val goalProgress = if (weeklyGoal > 0) {
        (thisWeekDollars / weeklyGoal).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    val showThisWeekChip = uiState.filter != LoadFilter.THIS_WEEK
    val totalLoadCount = pagedLoads?.itemCount ?: recentLoads.size
    val previewCount = TABLET_HOME_PREVIEW_LOADS
    val previewLoads = if (pagedLoads != null) {
        (0 until minOf(totalLoadCount, previewCount)).mapNotNull { index -> pagedLoads[index] }
    } else {
        recentLoads.take(previewCount)
    }
    var showAllLoads by rememberSaveable { mutableStateOf(false) }
    val expanded = showAllLoads && totalLoadCount > previewCount
    val thresholds by hiltViewModel<RpmThresholdsViewModel>().thresholds.collectAsStateWithLifecycle()

    val screenPad = adaptiveHorizontalPadding()
    // GB-137 area 8 #1: lay out by the pane's real width, not the screen's. In the landscape
    // list-detail split the journal column is ~400 dp, and the desktop header/stat row broke there.
    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
        val wide = tabletDashboardWide(sidebarWide, maxWidth.value)
        val pagePad = tabletDashboardPadding(maxWidth.value, screenPad)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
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
                            onSelectAllLoads = viewModel::selectAllLoads,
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
                        if (totalLoadCount > 0) {
                            SoftRecentCard(
                                modifier = Modifier.weight(1.35f),
                                loads = previewLoads,
                                onLoadClick = onLoadClick,
                                totalCount = totalLoadCount,
                                expanded = expanded,
                                onToggleExpanded = { showAllLoads = !showAllLoads },
                            )
                        }
                        SoftGoalCard(
                            modifier = Modifier.weight(1f),
                            weeklyGoal = weeklyGoal,
                            currentGross = thisWeekDollars,
                            progress = goalProgress,
                            onOpenWeeklyGoal = onOpenWeeklyGoal,
                            showThisWeekChip = showThisWeekChip,
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (totalLoadCount > 0) {
                            SoftRecentCard(
                                modifier = Modifier.fillMaxWidth(),
                                loads = previewLoads,
                                onLoadClick = onLoadClick,
                                totalCount = totalLoadCount,
                                expanded = expanded,
                                onToggleExpanded = { showAllLoads = !showAllLoads },
                            )
                        }
                        SoftGoalCard(
                            modifier = Modifier.fillMaxWidth(),
                            weeklyGoal = weeklyGoal,
                            currentGross = thisWeekDollars,
                            progress = goalProgress,
                            onOpenWeeklyGoal = onOpenWeeklyGoal,
                            showThisWeekChip = showThisWeekChip,
                        )
                    }
                }
            }

            if (expanded) {
                val extraCount = (totalLoadCount - previewCount).coerceAtLeast(0)
                items(
                    count = extraCount,
                    key = { offset ->
                        val index = previewCount + offset
                        pagedLoads?.peek(index)?.id
                            ?: recentLoads.getOrNull(index)?.id
                            ?: "tablet-load-$index"
                    },
                    contentType = { "load" },
                ) { offset ->
                    val index = previewCount + offset
                    val load = pagedLoads?.get(index) ?: recentLoads.getOrNull(index) ?: return@items
                    val cards = rememberLoadCards(listOf(load), thresholds)
                    cards.firstOrNull()?.let { card ->
                        SoftLoadRow(card = card, onClick = { onLoadClick(card.id) })
                    }
                }
            }

            if (totalLoadCount == 0) {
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
}

/** Wide desktop header and one-row stats only when the pane itself is wide enough. */
internal fun tabletDashboardWide(sidebarWide: Boolean, paneWidthDp: Float): Boolean =
    sidebarWide && paneWidthDp >= TABLET_WIDE_PANE_MIN_DP

/** A narrow pane keeps 16 dp side padding instead of the screen-level 32 dp. */
internal fun tabletDashboardPadding(paneWidthDp: Float, screenPad: Dp): Dp =
    if (paneWidthDp < TABLET_NARROW_PANE_DP) 16.dp else screenPad

internal const val TABLET_WIDE_PANE_MIN_DP = 700f
private const val TABLET_NARROW_PANE_DP = 600f
