package com.truckerload.presentation.screens.goal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.icons.AppIcons

@Composable
@Suppress("MaxLineLength") // ktlint keeps a signature that fits in 140 on one line; detekt's default is 120.
internal fun GoalWeekSwitcher(weekLabel: String, paging: GoalWeekPaging, onHero: Color, accent: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WeekStepButton(
            icon = AppIcons.ChevronLeft,
            description = stringResource(R.string.a11y_previous_week),
            onClick = paging.onPreviousWeek,
            tint = onHero,
        )
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = weekLabel,
                color = onHero,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!paging.viewingCurrentWeek) {
                Text(
                    text = stringResource(R.string.goal_back_to_current_week),
                    color = accent,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .wrapContentHeight(Alignment.CenterVertically)
                        .clickable(role = Role.Button, onClick = paging.onBackToCurrentWeek)
                        .padding(horizontal = 8.dp),
                )
            }
        }
        WeekStepButton(
            icon = AppIcons.ChevronRight,
            description = stringResource(R.string.a11y_next_week),
            enabled = !paging.viewingCurrentWeek,
            onClick = paging.onNextWeek,
            tint = onHero,
        )
    }
}

@Composable
@Suppress("MaxLineLength")
private fun WeekStepButton(icon: ImageVector, description: String, onClick: () -> Unit, tint: Color, enabled: Boolean = true) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = tint,
            disabledContentColor = tint.copy(alpha = DISABLED_ICON_ALPHA),
        ),
    ) {
        Icon(icon, contentDescription = description)
    }
}

private const val DISABLED_ICON_ALPHA = 0.38f
