package com.truckerload.presentation.screens.feedback

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.feedback.ImprovementFeedbackMail
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton

private const val SELECTED_FILL_ALPHA = 0.18f

/**
 * Topic pill. Unselected: navy card surface with the card border. Selected: gold outline,
 * translucent gold fill and gold text, so the solid gold stays reserved for the Send button.
 */
@Composable
internal fun FeedbackTopicChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val brand = LocalBrandPalette.current
    val tc = LocalTruckColors.current
    val gold = tc.AccentPrimary
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(percent = 50),
        color = if (selected) gold.copy(alpha = SELECTED_FILL_ALPHA) else brand.card,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) gold else brand.cardBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (selected) gold else tc.TextPrimary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Opt-in (on by default) for the app version, Android version and phone model lines. */
@Suppress("MaxLineLength")
@Composable
internal fun FeedbackDiagnosticsToggle(
    checked: Boolean,
    preview: String,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tc = LocalTruckColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        ) {
            Text(
                text = stringResource(R.string.improve_diagnostics_toggle),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.TextPrimary,
            )
            Text(
                text = preview,
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
            )
        }
    }
}

/** Shown for the "Works" topic: a store rating helps other drivers find the app. */
@Composable
internal fun FeedbackRateCard(onRate: () -> Unit, modifier: Modifier = Modifier) {
    val tc = LocalTruckColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = tc.AccentPrimary.copy(alpha = SELECTED_FILL_ALPHA / 2),
        border = BorderStroke(1.dp, tc.AccentPrimary),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.improve_rate_card),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.TextPrimary,
            )
            OutlinedButton(onClick = onRate, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.about_rate_app))
            }
        }
    }
}

/** Topic chips in two columns (Bug / broken, Improvement / New feature, Love it). */
@Composable
internal fun FeedbackTopicGrid(
    selected: ImprovementFeedbackMail.Topic,
    onSelect: (ImprovementFeedbackMail.Topic) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ImprovementFeedbackMail.Topic.displayOrder.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { option ->
                    FeedbackTopicChip(
                        label = stringResource(feedbackTopicLabelRes(option)),
                        selected = selected == option,
                        onClick = { onSelect(option) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

internal fun feedbackTopicLabelRes(topic: ImprovementFeedbackMail.Topic): Int = when (topic) {
    ImprovementFeedbackMail.Topic.ADD -> R.string.improve_topic_add
    ImprovementFeedbackMail.Topic.IMPROVE -> R.string.improve_topic_improve
    ImprovementFeedbackMail.Topic.WORKS -> R.string.improve_topic_works
    ImprovementFeedbackMail.Topic.BROKEN -> R.string.improve_topic_broken
}
