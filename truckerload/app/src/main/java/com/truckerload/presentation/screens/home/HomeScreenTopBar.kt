package com.truckerload.presentation.screens.home

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.truckerload.R
import com.truckerload.domain.filter.LoadFilter
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.UiDimens

private val BrandTitleMaxSize = 20.sp
private val BrandTitleMinSize = 12.sp
private val BrandTitleAutoSizeStep = 0.5.sp
private val TopBarMinHeight = 56.dp
private val TopBarHorizontalPadding = 4.dp
private val BrandTitleEndPadding = 2.dp
private val PrivacyLockIconSize = 18.dp

/** Compact one-row top bar (56 dp): [menu] TruckoRig + lock ... [search] [share]. */
@Composable
@Suppress("UnusedParameter")
internal fun HomeScreenTopBar(
    welcomeName: String = "",
    weekLabel: String = "",
    filter: LoadFilter = LoadFilter.THIS_WEEK,
    openDrawer: () -> Unit,
    onSearchToggle: () -> Unit,
    onOpenPrivacy: () -> Unit = {},
    onShare: () -> Unit = {},
    onAvatar: () -> Unit = {},
) {
    val tc = LocalTruckColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TopBarMinHeight)
            .padding(start = TopBarHorizontalPadding, end = TopBarHorizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = openDrawer) {
            Icon(
                AppIcons.Menu,
                contentDescription = stringResource(R.string.common_menu),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        // Title + lock share leftover width so "TruckoRig" is measured after the
        // 48 dp actions. Auto-size keeps the full brand name on narrow phones
        // and at large font scales.
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_brand_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = BrandTitleMinSize,
                    maxFontSize = BrandTitleMaxSize,
                    stepSize = BrandTitleAutoSizeStep,
                ),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(end = BrandTitleEndPadding)
                    .semantics { heading() },
            )
            IconButton(onClick = onOpenPrivacy) {
                Icon(
                    AppIcons.Lock,
                    contentDescription = stringResource(R.string.privacy_badge_device_only),
                    tint = tc.AccentPrimary,
                    modifier = Modifier.size(PrivacyLockIconSize),
                )
            }
        }
        IconButton(
            onClick = onSearchToggle,
            modifier = Modifier.size(UiDimens.ToolbarTouchTarget),
        ) {
            Icon(
                AppIcons.Search,
                contentDescription = stringResource(R.string.home_cd_search),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        HomePeriodShareButton(onClick = onShare)
    }
}
