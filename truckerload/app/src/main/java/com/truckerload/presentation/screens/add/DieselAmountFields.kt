package com.truckerload.presentation.screens.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.components.blurGate
import com.truckerload.presentation.components.errorSupport
import com.truckerload.presentation.components.formKeyboard
import com.truckerload.presentation.components.formKeyboardActions
import com.truckerload.presentation.components.rememberBlurGate
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.AppTypography
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.UiDimens
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.utils.FieldErrors
import java.util.Locale

@Composable
fun DieselAmountFields(
    uiState: AddDieselUiState,
    onGallonsChange: (String) -> Unit,
    onPriceChange: (String) -> Unit,
    onDiscountChange: (String) -> Unit,
    onLocationChange: (String) -> Unit,
    onImagePicked: (android.net.Uri) -> Unit,
    compact: Boolean = false,
    onPrintedTotalChange: ((String) -> Unit)? = null,
    onSubmit: () -> Unit = {},
) {
    val tc = LocalTruckColors.current
    val gallonsGate = rememberBlurGate()
    val priceGate = rememberBlurGate()
    val discountGate = rememberBlurGate()
    val gallonsFocus = remember { FocusRequester() }
    val priceFocus = remember { FocusRequester() }
    val discountFocus = remember { FocusRequester() }
    val gallonsError = FieldErrors.gallonsRes(uiState.gallonsText)
    val priceError = FieldErrors.unitPriceRes(uiState.pricePerGallonText)
    val discountError = FieldErrors.discountRes(uiState.discountPriceText, uiState.pricePerGallonText)
    val showGallons = gallonsGate.visibleRes(gallonsError, uiState.showFieldErrors)
    val showPrice = priceGate.visibleRes(priceError, uiState.showFieldErrors)
    val showDiscount = discountGate.visibleRes(discountError, uiState.showFieldErrors)
    val submitIfValid = {
        val discountOk = compact || discountError == null
        if (gallonsError == null && priceError == null && discountOk) onSubmit()
    }
    LaunchedEffect(uiState.fieldErrorNonce) {
        if (uiState.fieldErrorNonce == 0) return@LaunchedEffect
        val target = when {
            gallonsError != null -> gallonsFocus
            priceError != null -> priceFocus
            !compact && discountError != null -> discountFocus
            else -> null
        }
        target?.let { runCatching { it.requestFocus() } }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DieselReceiptCaptureRow(
            enabled = !uiState.isSaving,
            isScanning = uiState.isScanning,
            onImagePicked = onImagePicked,
        )
        uiState.scanMessage?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = if (uiState.gallons == null && uiState.pricePerGallon == null) {
                    tc.TextSecondary
                } else {
                    tc.AccentProfit
                },
            )
        }
        OutlinedTextField(
            value = uiState.locationText,
            onValueChange = onLocationChange,
            label = { Text(stringResource(R.string.add_diesel_location)) },
            placeholder = {
                Text(
                    if (uiState.isResolvingLocation) {
                        stringResource(R.string.add_diesel_location_resolving)
                    } else {
                        stringResource(R.string.add_diesel_location_hint)
                    },
                )
            },
            trailingIcon = {
                if (uiState.isResolvingLocation) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = UiDimens.InputMinHeight),
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = formKeyboard(KeyboardType.Text),
            keyboardActions = formKeyboardActions(),
            colors = AppTextFieldDefaults.outlined(),
            singleLine = true,
            supportingText = if (LocalDieselLocationDenied.current && uiState.locationText.isBlank()) {
                { Text(stringResource(R.string.add_diesel_location_denied)) }
            } else {
                null
            },
        )
        OutlinedTextField(
            value = uiState.gallonsText,
            onValueChange = onGallonsChange,
            label = {
                Text(
                    stringResource(
                        if (com.truckerload.domain.units.DisplayUnits.isMetric) {
                            R.string.add_diesel_gallons_km
                        } else {
                            R.string.add_diesel_gallons
                        },
                    ),
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = UiDimens.InputMinHeight)
                .focusRequester(gallonsFocus)
                .blurGate(gallonsGate),
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = formKeyboard(KeyboardType.Decimal),
            keyboardActions = formKeyboardActions(),
            isError = showGallons != null,
            supportingText = errorSupport(showGallons),
            colors = AppTextFieldDefaults.outlined(),
            singleLine = true,
        )
        OutlinedTextField(
            value = uiState.pricePerGallonText,
            onValueChange = onPriceChange,
            label = {
                Text(
                    stringResource(
                        if (com.truckerload.domain.units.DisplayUnits.isMetric) {
                            R.string.add_diesel_price_per_gallon_km
                        } else {
                            R.string.add_diesel_price_per_gallon
                        },
                    ),
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = UiDimens.InputMinHeight)
                .focusRequester(priceFocus)
                .blurGate(priceGate),
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = formKeyboard(KeyboardType.Decimal, done = compact),
            keyboardActions = formKeyboardActions(onDone = if (compact) submitIfValid else null),
            isError = showPrice != null,
            supportingText = errorSupport(showPrice),
            colors = AppTextFieldDefaults.outlined(),
            singleLine = true,
        )
        if (!compact) {
            OutlinedTextField(
                value = uiState.discountPriceText,
                onValueChange = onDiscountChange,
                label = { Text(stringResource(R.string.add_diesel_discount_price)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = UiDimens.InputMinHeight)
                    .focusRequester(discountFocus)
                    .blurGate(discountGate),
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = formKeyboard(KeyboardType.Decimal, done = true),
                keyboardActions = formKeyboardActions(onDone = submitIfValid),
                isError = showDiscount != null,
                supportingText = errorSupport(showDiscount),
                colors = AppTextFieldDefaults.outlined(),
                singleLine = true,
            )
        }
        if (!compact && onPrintedTotalChange != null) {
            DieselPrintedTotalField(uiState = uiState, onChange = onPrintedTotalChange)
        }
        uiState.paidTotal?.let { total ->
            Text(
                text = stringResource(R.string.p0_05_diesel_paid_total, MoneyFormat.formatCurrency(total)),
                style = if (compact) MaterialTheme.typography.titleMedium else AppTypography.HeroNumber,
                color = tc.TextPrimary,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        uiState.savings?.takeIf { it.isPositive() }?.let { saved ->
            Text(
                text = stringResource(R.string.add_diesel_you_saved, MoneyFormat.formatCurrency(saved)),
                style = MaterialTheme.typography.titleMedium,
                color = tc.AccentProfit,
            )
        }
        uiState.gallons?.let { gallons ->
            Text(
                text = stringResource(
                    if (com.truckerload.domain.units.DisplayUnits.isMetric) {
                        R.string.add_diesel_gallons_preview_km
                    } else {
                        R.string.add_diesel_gallons_preview
                    },
                    String.format(Locale.US, "%.2f", gallons),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
            )
        }
    }
}
