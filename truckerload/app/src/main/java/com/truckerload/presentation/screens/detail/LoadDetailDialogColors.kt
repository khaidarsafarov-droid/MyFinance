package com.truckerload.presentation.screens.detail

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import com.truckerload.presentation.theme.LocalTruckColors

/** Gold outline on the midnight field so a dialog input stays visible at night. */
@Composable
internal fun loadDetailDialogFieldColors(): TextFieldColors {
    val cs = MaterialTheme.colorScheme
    val danger = LocalTruckColors.current.Danger
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = cs.onSurface,
        unfocusedTextColor = cs.onSurface,
        disabledTextColor = cs.onSurfaceVariant,
        errorTextColor = cs.onSurface,
        cursorColor = cs.primary,
        errorCursorColor = danger,
        focusedBorderColor = cs.primary,
        unfocusedBorderColor = cs.primary,
        disabledBorderColor = cs.outline,
        errorBorderColor = danger,
        focusedLabelColor = cs.primary,
        unfocusedLabelColor = cs.onSurface,
        disabledLabelColor = cs.onSurfaceVariant,
        errorLabelColor = danger,
        focusedContainerColor = cs.surfaceVariant,
        unfocusedContainerColor = cs.surfaceVariant,
        disabledContainerColor = cs.surfaceVariant,
        errorContainerColor = cs.surfaceVariant,
        focusedSupportingTextColor = cs.onSurfaceVariant,
        unfocusedSupportingTextColor = cs.onSurfaceVariant,
        errorSupportingTextColor = danger,
    )
}
