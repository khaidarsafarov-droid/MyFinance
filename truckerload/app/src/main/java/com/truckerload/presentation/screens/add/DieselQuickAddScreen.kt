package com.truckerload.presentation.screens.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlTextButton as TextButton
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.formatDateForDisplay

@Composable
@Suppress("LongMethod")
fun DieselQuickAddScreen(onDone: () -> Unit, onCancel: () -> Unit, imeBottom: Dp = 0.dp) {
    val viewModel: AddDieselViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val tc = LocalTruckColors.current
    val locale = LocalLocale.current.platformLocale

    var locationDenied by remember { mutableStateOf(false) }
    DieselLocationPermissionEffect(
        onGranted = {
            locationDenied = false
            viewModel.ensureLocation()
        },
        onDenied = { locationDenied = true },
    )

    LaunchedEffect(uiState.saved) {
        if (uiState.saved) {
            viewModel.clearSaved()
            onDone()
        }
    }

    val composeIme = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val keyboard = maxOf(imeBottom, composeIme)
    // Cap only while the keyboard is open. Closed, the card stays wrap-content.
    val maxHeight = (LocalConfiguration.current.screenHeightDp.dp - keyboard - 24.dp)
        .coerceAtLeast(180.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        shape = RoundedCornerShape(24.dp),
        color = tc.Background,
        tonalElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (keyboard > 0.dp) Modifier.heightIn(max = maxHeight) else Modifier)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.add_diesel_quick_add_title),
                style = MaterialTheme.typography.titleLarge,
                color = tc.TextPrimary,
            )
            Text(
                text = stringResource(
                    R.string.add_diesel_quick_add_hint,
                    formatDateForDisplay(uiState.recordedAtMillis, locale),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
            )
            CompositionLocalProvider(LocalDieselLocationDenied provides locationDenied) {
                DieselAmountFields(
                    uiState = uiState,
                    onGallonsChange = viewModel::setGallonsText,
                    onPriceChange = viewModel::setPricePerGallonText,
                    onDiscountChange = viewModel::setDiscountPriceText,
                    onLocationChange = viewModel::setLocationText,
                    onImagePicked = viewModel::scanReceipt,
                    compact = false,
                    onSubmit = viewModel::save,
                )
            }
            uiState.error?.let { error ->
                Text(
                    text = error,
                    color = tc.AccentExpense,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.common_cancel))
                }
                Button(
                    onClick = viewModel::save,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp),
                    enabled = !uiState.isSaving && !uiState.isScanning,
                ) {
                    Text(stringResource(R.string.add_diesel_confirm))
                }
            }
        }
    }
}
