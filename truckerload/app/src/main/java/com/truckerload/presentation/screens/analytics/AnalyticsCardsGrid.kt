package com.truckerload.presentation.screens.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.truckerload.domain.finance.MyNumbersView
import com.truckerload.domain.model.Load
import com.truckerload.presentation.motion.staggeredEntrance
import com.truckerload.presentation.utils.useTwoPaneLayout

/**
 * Analytics cards (8#8). Phones keep one column; wide two-pane tablets lay the cards out two per row,
 * like the iOS Analytics grid: KPI | paychecks, chart | top routes, weekday full width.
 */
@Composable
internal fun AnalyticsCardsGrid(
    view: MyNumbersView,
    uiState: AnalyticsUiState,
    viewModel: AnalyticsViewModel,
    onLoadClick: (String) -> Unit,
) {
    Box(Modifier.staggeredEntrance(0, "analytics-hero-${view.hashCode()}")) { MyNumbersHero(view) }
    val chart: @Composable () -> Unit = {
        MyNumbersChartCard(
            view = view,
            mode = if (view.showNet) uiState.chartMode else ChartMode.GROSS,
            selectedIndex = uiState.selectedBucketIndex,
            selectedLoads = uiState.selectedBucketLoads,
            onMode = viewModel::setChartMode,
            onSelect = viewModel::selectBucket,
            onLoadClick = onLoadClick,
        )
    }
    val routes: @Composable () -> Unit = {
        MyNumbersRoutesCard(view, uiState.loads, uiState.routeSort, viewModel::setRouteSort)
    }
    if (useTwoPaneLayout()) {
        AnalyticsCardRow(left = { MyNumbersKpiGrid(view) }, right = { MyNumbersPaychecksCard(view) })
        AnalyticsCardRow(left = chart, right = routes)
    } else {
        Box(Modifier.staggeredEntrance(STAGGER_KPI, "analytics-kpi")) { MyNumbersKpiGrid(view) }
        Box(Modifier.staggeredEntrance(STAGGER_PAY, "analytics-pay")) { MyNumbersPaychecksCard(view) }
        Box(Modifier.staggeredEntrance(STAGGER_CHART, "analytics-chart")) { chart() }
        Box(Modifier.staggeredEntrance(STAGGER_ROUTES, "analytics-routes")) { routes() }
    }
    Box(Modifier.staggeredEntrance(STAGGER_WEEKDAY, "analytics-weekday")) {
        MyNumbersWeekdayCard(view, uiState.weekdayMode, viewModel::setWeekdayMode)
    }
}

@Composable
private fun AnalyticsCardRow(left: @Composable () -> Unit, right: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { left() }
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { right() }
    }
}

private const val STAGGER_KPI = 1
private const val STAGGER_PAY = 2
private const val STAGGER_CHART = 3
private const val STAGGER_ROUTES = 4
private const val STAGGER_WEEKDAY = 5
