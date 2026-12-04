package com.truckerload.presentation.screens.goal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.goal.DayLoadShare
import com.truckerload.domain.goal.DayPlanRow
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.LocalBrandPalette

/**
 * Loads and TONU behind one day's amount, plus the "day off / 34h reset" switch
 * (Gemini Goal review, P2).
 */
@Composable
@Suppress("MaxLineLength")
internal fun GoalDayLoadsPanel(row: DayPlanRow, loads: List<DayLoadShare>, onToggleOff: () -> Unit, allowOffToggle: Boolean = true) {
    val brand = LocalBrandPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 40.dp, bottom = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(brand.container)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (loads.isEmpty()) {
            Text(
                text = stringResource(R.string.goal_day_no_loads),
                color = brand.textSecondary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        loads.forEach { load -> DayLoadLine(load) }
        if (allowOffToggle) {
            OffDayToggle(row = row, onToggleOff = onToggleOff)
        }
    }
}

@Composable
private fun OffDayToggle(row: DayPlanRow, onToggleOff: () -> Unit) {
    val brand = LocalBrandPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onToggleOff),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (row.offDay) AppIcons.Today else AppIcons.DarkMode,
            contentDescription = null,
            tint = brand.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(if (row.offDay) R.string.goal_day_mark_work else R.string.goal_day_mark_off),
            color = brand.primary,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun DayLoadLine(load: DayLoadShare) {
    val brand = LocalBrandPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = load.title,
                color = brand.textPrimary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (load.share != load.loadTotal) {
                val share = load.share.wholeDollars()
                val total = load.loadTotal.wholeDollars()
                Text(
                    text = stringResource(R.string.goal_day_load_share, share, total),
                    color = brand.textSecondary,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                )
            }
        }
        if (load.isTonu) {
            Text(
                text = stringResource(R.string.goal_tonu_tag),
                color = brand.goldTagText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(brand.goldTagBg)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Text(
            text = load.share.wholeDollars(),
            color = brand.textPrimary,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
        )
    }
}
