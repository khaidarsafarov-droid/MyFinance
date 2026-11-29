package com.truckerload.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.UiDimens

/** Contrast close control for fullscreen overlays (map, receipt). 48 dp target. */
@Composable
fun OverlayCloseButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = stringResource(R.string.common_close),
) {
    val tc = LocalTruckColors.current
    IconButton(
        onClick = onClick,
        modifier = modifier
            .statusBarsPadding()
            .size(UiDimens.ToolbarTouchTarget)
            .background(tc.CardBackground.copy(alpha = 0.85f), CircleShape)
            .border(1.dp, tc.AccentPrimary, CircleShape),
    ) {
        Icon(
            imageVector = AppIcons.Close,
            contentDescription = contentDescription,
            tint = tc.TextPrimary,
        )
    }
}
