package com.truckerload.presentation.screens.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.theme.LocalTruckColors
import kotlinx.coroutines.delay

private const val NOTICE_VISIBLE_MS = 2_500L

/** Capsule under the top bar confirming that pull-to-refresh updated the journal. */
@Composable
@Suppress("MagicNumber")
internal fun HomeRefreshNotice(visible: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val tc = LocalTruckColors.current
    LaunchedEffect(visible) {
        if (visible) {
            delay(NOTICE_VISIBLE_MS)
            onDismiss()
        }
    }
    AnimatedVisibility(visible = visible, modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(50),
            color = tc.CardBackground,
            modifier = Modifier.padding(top = 8.dp),
        ) {
            Text(
                text = stringResource(R.string.home_refresh_notice),
                style = MaterialTheme.typography.labelLarge,
                color = tc.TextPrimary,
                modifier = Modifier
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
