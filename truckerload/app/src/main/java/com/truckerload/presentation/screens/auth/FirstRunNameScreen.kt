package com.truckerload.presentation.screens.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.data.preferences.LocalDeviceOnboarding
import com.truckerload.presentation.components.AppBrandLogo
import com.truckerload.presentation.components.FillViewportScrollColumn
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.components.TlButton as Button

@Composable
fun FirstRunNameScreen(viewModel: FirstRunViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    Box(modifier = Modifier.fillMaxSize().background(LocalBrandPalette.current.page)) {
        FillViewportScrollColumn(
            contentPadding = PaddingValues(all = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            FirstRunNameForm(uiState = uiState, focusManager = focusManager, viewModel = viewModel)
        }
    }
}

@Composable
private fun FirstRunNameForm(uiState: FirstRunUiState, focusManager: FocusManager, viewModel: FirstRunViewModel) {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        FirstRunNameHeader()
        FirstRunGivenField(uiState = uiState, onChange = viewModel::onGivenNameChanged)
        Spacer(modifier = Modifier.height(height = 12.dp))
        FamilyField(
            state = uiState,
            focus = focusManager,
            onSave = viewModel::onSave,
            onChange = viewModel::onFamilyNameChanged,
        )
        FirstRunNameError(resId = uiState.errorMessageRes)
        FirstRunNameActions(uiState = uiState, focusManager = focusManager, viewModel = viewModel)
    }
}

@Composable
private fun FirstRunNameHeader() {
    AppBrandLogo(size = 112.dp)
    Spacer(modifier = Modifier.height(height = 20.dp))
    Text(
        text = stringResource(R.string.first_run_title),
        style = MaterialTheme.typography.headlineLarge,
        color = LocalBrandPalette.current.textPrimary,
        textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(height = 8.dp))
    Text(
        text = stringResource(R.string.first_run_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = LocalBrandPalette.current.textSecondary,
        textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(height = 24.dp))
}

@Composable
private fun FirstRunGivenField(uiState: FirstRunUiState, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = uiState.givenName,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        enabled = !uiState.isSaving,
        singleLine = true,
        label = { Text(stringResource(R.string.analytics_share_given_name)) },
        colors = AppTextFieldDefaults.outlined(),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
    )
}

@Composable
private fun FamilyField(state: FirstRunUiState, focus: FocusManager, onSave: () -> Unit, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = state.familyName,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        enabled = !state.isSaving,
        singleLine = true,
        label = { Text(stringResource(R.string.analytics_share_family_name)) },
        colors = AppTextFieldDefaults.outlined(),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            focus.clearFocus()
            onSave()
        }),
    )
}

@Composable
private fun FirstRunNameError(resId: Int?) {
    if (resId != null) {
        Spacer(modifier = Modifier.height(height = 12.dp))
        Text(
            text = stringResource(resId),
            style = MaterialTheme.typography.bodySmall,
            color = LocalTruckColors.current.AccentExpense,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun FirstRunNameActions(uiState: FirstRunUiState, focusManager: FocusManager, viewModel: FirstRunViewModel) {
    val canSave = LocalDeviceOnboarding.namesAreValid(uiState.givenName, uiState.familyName) && !uiState.isSaving
    Spacer(modifier = Modifier.height(height = 24.dp))
    Button(
        onClick = {
            focusManager.clearFocus()
            viewModel.onSave()
        },
        enabled = canSave,
        modifier = Modifier.fillMaxWidth().height(height = 52.dp),
    ) {
        FirstRunButtonFace(
            saving = uiState.isSaving && !uiState.savingSkip,
            label = stringResource(R.string.common_save),
            indicator = MaterialTheme.colorScheme.onPrimary,
            labelColor = Color.Unspecified,
        )
    }
    TextButton(
        onClick = {
            focusManager.clearFocus()
            viewModel.onSkip()
        },
        enabled = !uiState.isSaving,
        modifier = Modifier.fillMaxWidth(),
    ) {
        FirstRunButtonFace(
            saving = uiState.isSaving && uiState.savingSkip,
            label = stringResource(R.string.first_run_skip),
            indicator = LocalTruckColors.current.TextSecondary,
            labelColor = LocalTruckColors.current.TextSecondary,
        )
    }
}

@Composable
private fun FirstRunButtonFace(saving: Boolean, label: String, indicator: Color, labelColor: Color) {
    if (saving) {
        CircularProgressIndicator(
            modifier = Modifier.size(size = 22.dp),
            color = indicator,
            strokeWidth = 2.dp,
        )
    } else {
        Text(text = label, color = labelColor)
    }
}
