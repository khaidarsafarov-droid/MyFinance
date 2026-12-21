package com.truckerload.presentation.screens.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.motion.DepthModalBottomSheet
import com.truckerload.presentation.theme.LocalTruckColors

/** Parses a typed weekly goal; null when it is not a positive amount. */
internal fun parseSetGoalAmount(text: String): Double? {
    val value = text.trim().replace(',', '.').replace("$", "").toDoubleOrNull() ?: return null
    return value.takeIf { it.isFinite() && it > 0.0 }
}

/** Bottom sheet to enter the weekly goal without leaving Home. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeSetGoalSheet(onSave: (Double) -> Unit, onDismiss: () -> Unit) {
    val tc = LocalTruckColors.current
    var text by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }
    DepthModalBottomSheet(onDismissRequest = onDismiss, containerColor = tc.CardBackground) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(
                text = stringResource(R.string.home_set_goal_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                color = tc.TextPrimary,
            )
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    showError = false
                },
                label = { Text(stringResource(R.string.home_set_goal_sheet_hint)) },
                isError = showError,
                supportingText = if (showError) {
                    { Text(stringResource(R.string.home_set_goal_sheet_error)) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            Button(
                onClick = {
                    val amount = parseSetGoalAmount(text)
                    if (amount == null) showError = true else onSave(amount)
                },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 24.dp),
            ) {
                Text(stringResource(R.string.common_save))
            }
        }
    }
}
