package com.truckerload.presentation.screens.map

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.presentation.components.MapSkeleton
import com.truckerload.presentation.components.ScreenLoadError
import com.truckerload.presentation.components.SoftAppPageScaffold

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(onBack: () -> Unit = {}, embedded: Boolean = false, onAddLoad: () -> Unit = {}) {
    val viewModel: MapViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    if (embedded) {
        MapScreenBody(
            padding = PaddingValues(0.dp),
            uiState = uiState,
            viewModel = viewModel,
            showToolbarTitle = true,
            onAddLoad = onAddLoad,
        )
    } else {
        SoftAppPageScaffold(
            title = stringResource(R.string.map_title),
            useDashboardHero = true,
            showBack = true,
            onBack = onBack,
            showPhoneMenu = false,
        ) { padding ->
            MapScreenBody(
                padding = padding,
                uiState = uiState,
                viewModel = viewModel,
                showToolbarTitle = false,
                onAddLoad = onAddLoad,
            )
        }
    }
}

@Composable
private fun MapScreenBody(
    padding: PaddingValues,
    uiState: MapUiState,
    viewModel: MapViewModel,
    showToolbarTitle: Boolean,
    onAddLoad: () -> Unit,
) {
    var mapFullscreen by remember { mutableStateOf(false) }
    if (uiState.isLoading) {
        MapSkeleton(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        )
        return
    }
    if (uiState.errorMessage != null) {
        ScreenLoadError(
            onRetry = viewModel::refresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        )
        return
    }
    if (mapFullscreen) {
        FullscreenHeatmapDialog(
            metrics = uiState.view.metrics,
            selectedCode = uiState.selectedStateCode,
            onStateSelected = viewModel::setSelectedState,
            onDismiss = { mapFullscreen = false },
        )
    }
    MapScreenColumn(
        padding = padding,
        uiState = uiState,
        showToolbarTitle = showToolbarTitle,
        showMap = !mapFullscreen,
        actions = MapActions(
            onPeriod = viewModel::setPeriod,
            onDirection = viewModel::setDirection,
            onBasis = viewModel::setMilesBasis,
            onStateSelected = viewModel::setSelectedState,
            onExpand = { mapFullscreen = true },
            onAddLoad = onAddLoad,
        ),
    )
}
