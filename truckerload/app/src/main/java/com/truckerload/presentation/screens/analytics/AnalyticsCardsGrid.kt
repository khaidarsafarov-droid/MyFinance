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
import com.truckerload.domain.model.Load
import com.truckerload.domain.finance.MyNumbersView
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
    MyNumbersHero(view)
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
        MyNumbersKpiGrid(view)
        MyNumbersPaychecksCard(view)
        chart()
        routes()
    }
    MyNumbersWeekdayCard(view, uiState.weekdayMode, viewModel::setWeekdayMode)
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
