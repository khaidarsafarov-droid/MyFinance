package com.truckerload.presentation.theme

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.runtime.Composable

/** Midnight & Gold clock so a quiet-hours picker is not a white Material dialog. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun midnightTimePickerColors() = run {
    val tc = LocalTruckColors.current
    TimePickerDefaults.colors(
        containerColor = tc.CardBackground,
        clockDialColor = tc.SurfaceSecondary,
        clockDialSelectedContentColor = tc.OnAccent,
        clockDialUnselectedContentColor = tc.TextPrimary,
        selectorColor = tc.AccentPrimary,
        periodSelectorBorderColor = tc.Divider,
        periodSelectorSelectedContainerColor = tc.AccentPrimary,
        periodSelectorUnselectedContainerColor = tc.SurfaceSecondary,
        periodSelectorSelectedContentColor = tc.OnAccent,
        periodSelectorUnselectedContentColor = tc.TextPrimary,
        timeSelectorSelectedContainerColor = tc.AccentPrimary,
        timeSelectorUnselectedContainerColor = tc.SurfaceSecondary,
        timeSelectorSelectedContentColor = tc.OnAccent,
        timeSelectorUnselectedContentColor = tc.TextPrimary,
    )
}
