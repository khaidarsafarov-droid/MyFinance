package com.truckerload.presentation.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.ux.ActivationChecklist
import com.truckerload.domain.ux.ActivationStep
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppTypography
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.adaptiveHorizontalPadding

/** Full "Quick setup" card: title, "X of 4", close button, four steps with vector state icons. */
@Suppress("LongMethod")
@Composable
fun ActivationChecklistCard(
    checklist: ActivationChecklist,
    onStepClick: (ActivationStep) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (checklist.allDone) return
    val tc = LocalTruckColors.current
    BentoGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = adaptiveHorizontalPadding(), vertical = 4.dp),
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.ux_activation_title),
                    style = AppTypography.CardTitle,
                    color = tc.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(
                        R.string.ux_activation_progress,
                        checklist.completedCount,
                        checklist.totalCount,
                    ),
                    style = AppTypography.Subtitle,
                    color = tc.TextSecondary,
                )
                ChecklistCloseButton(onDismiss)
            }
            LinearProgressIndicator(
                progress = { checklist.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 12.dp)
                    .height(8.dp),
                color = tc.AccentPrimary,
                trackColor = tc.TextSecondary.copy(alpha = 0.2f),
            )
            checklist.steps.forEach { (step, done) ->
                ChecklistStepRow(step = step, done = done, onClick = { onStepClick(step) })
            }
        }
    }
}

@Composable
private fun ChecklistStepRow(step: ActivationStep, done: Boolean, onClick: () -> Unit) {
    val tc = LocalTruckColors.current
    val state = stringResource(if (done) R.string.home_step_completed else R.string.home_step_not_completed)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .then(if (!done) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 2.dp, horizontal = 0.dp)
            .semantics(mergeDescendants = true) { stateDescription = state },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (done) AppIcons.CheckCircle else AppIcons.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) tc.AccentProfit else tc.TextSecondary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(stepLabelRes(step)),
            style = MaterialTheme.typography.bodyMedium,
            color = if (done) tc.TextSecondary else tc.TextPrimary,
            fontWeight = if (done) FontWeight.Normal else FontWeight.Medium,
        )
    }
}

@Composable
internal fun ChecklistCloseButton(onDismiss: () -> Unit) {
    IconButton(onClick = onDismiss) {
        Icon(
            AppIcons.Close,
            contentDescription = stringResource(R.string.home_checklist_dismiss),
            tint = LocalTruckColors.current.TextSecondary,
        )
    }
}

/** One line after the first load: "Quick setup · 2 of 4 · Next: Log a fuel stop" with a close button. */
@Suppress("MaxLineLength")
@Composable
fun ActivationChecklistBanner(checklist: ActivationChecklist, onClick: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    if (checklist.allDone) return
    val tc = LocalTruckColors.current
    val next = checklist.nextStep
    val progress = stringResource(R.string.ux_activation_progress, checklist.completedCount, checklist.totalCount)
    val text = if (next != null) {
        stringResource(R.string.home_checklist_banner_next, progress, stringResource(stepLabelRes(next)))
    } else {
        stringResource(R.string.ux_activation_title) + " · " + progress
    }
    BentoGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = adaptiveHorizontalPadding(), vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onClick)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tc.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Icon(AppIcons.ChevronRight, contentDescription = null, tint = tc.TextSecondary)
            }
            ChecklistCloseButton(onDismiss)
        }
    }
}

internal fun stepLabelRes(step: ActivationStep): Int = when (step) {
    ActivationStep.FIRST_LOAD -> R.string.ux_activation_step_load
    ActivationStep.WEEKLY_GOAL -> R.string.ux_activation_step_goal
    ActivationStep.FIRST_DIESEL -> R.string.ux_activation_step_diesel
    ActivationStep.PROFILE_SETUP -> R.string.ux_activation_step_profile
}
