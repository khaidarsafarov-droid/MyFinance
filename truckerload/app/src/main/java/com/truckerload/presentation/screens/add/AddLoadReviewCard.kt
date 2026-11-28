package com.truckerload.presentation.screens.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.parser.LoadCompleteness
import com.truckerload.domain.parser.LoadField
import com.truckerload.domain.parser.LoadReview
import com.truckerload.domain.parser.ReviewFlag
import com.truckerload.domain.parser.TimeWindowText
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors

@Composable
fun loadFieldLabel(field: LoadField): String = stringResource(
    when (field) {
        LoadField.RATE -> R.string.add_load_field_rate
        LoadField.PICKUP -> R.string.add_load_field_pickup
        LoadField.DELIVERY -> R.string.add_load_field_delivery
        LoadField.MILES -> if (com.truckerload.domain.units.DisplayUnits.isMetric) {
            R.string.add_load_field_miles_km
        } else {
            R.string.add_load_field_miles
        }
        LoadField.DATE -> R.string.add_load_field_date
        LoadField.TRIP_ID -> R.string.add_load_field_trip_id
    },
)

@Composable
private fun labels(fields: List<LoadField>): String =
    fields.map { loadFieldLabel(it) }.joinToString(", ")

/** Shows what the importer could not read, so the driver knows what to complete. */
@Composable
fun AddLoadReviewCard(
    completeness: LoadCompleteness,
    modifier: Modifier = Modifier,
    review: LoadReview? = null,
) {
    val tc = LocalTruckColors.current
    BentoGlassCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (completeness.isComplete) {
                Text(
                    text = stringResource(R.string.add_load_review_complete),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tc.Success,
                )
            } else {
                MissingFields(completeness)
            }
            review?.let { ReviewInsights(it) }
        }
    }
}

@Composable
private fun MissingFields(completeness: LoadCompleteness) {
    val tc = LocalTruckColors.current
    Text(
        text = stringResource(R.string.add_load_review_title),
        style = MaterialTheme.typography.titleSmall,
        color = tc.TextPrimary,
    )
    if (completeness.missingRequired.isNotEmpty()) {
        Text(
            text = stringResource(R.string.add_load_review_required, labels(completeness.missingRequired)),
            style = MaterialTheme.typography.bodySmall,
            color = tc.AccentExpense,
        )
    }
    if (completeness.missingOptional.isNotEmpty()) {
        Text(
            text = stringResource(R.string.add_load_review_optional, labels(completeness.missingOptional)),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
        )
    }
}

/** Warnings (yellow), fields worth a second look, and what was read about broker and appointment windows. */
@Composable
private fun ReviewInsights(review: LoadReview) {
    val tc = LocalTruckColors.current
    review.flags.sortedBy { it.ordinal }.forEach { flag ->
        Text(
            text = stringResource(flagText(flag)),
            style = MaterialTheme.typography.bodySmall,
            color = tc.Warning,
        )
    }
    if (review.lowConfidence.isNotEmpty()) {
        Text(
            text = stringResource(R.string.add_load_review_check, labels(review.lowConfidence.sortedBy { it.ordinal })),
            style = MaterialTheme.typography.bodySmall,
            color = tc.Warning,
        )
    }
    review.broker?.let {
        Text(
            text = stringResource(R.string.add_load_review_broker, it),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
        )
    }
    review.pickupWindow?.let { windowText(it) }?.let {
        Text(
            text = stringResource(R.string.add_load_review_pickup_window, it),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
        )
    }
    review.deliveryWindow?.let { windowText(it) }?.let {
        Text(
            text = stringResource(R.string.add_load_review_delivery_window, it),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
        )
    }
}

private fun flagText(flag: ReviewFlag): Int = when (flag) {
    ReviewFlag.RPM_LOW -> R.string.add_load_review_flag_rpm_low
    ReviewFlag.RPM_HIGH -> R.string.add_load_review_flag_rpm_high
    ReviewFlag.REVISED -> R.string.add_load_review_flag_revised
    ReviewFlag.PICKUP_AFTER_DELIVERY -> R.string.add_load_review_flag_pickup_after_delivery
    ReviewFlag.STOP_ORDER -> R.string.add_load_review_flag_stop_order
}

/** "2026-12-05 08:00–16:00", "08:00", or the date alone. */
internal fun windowText(window: TimeWindowText): String? {
    val time = listOfNotNull(window.start, window.end).joinToString("–").ifBlank { null }
    return listOfNotNull(window.date?.toString(), time).joinToString(" ").ifBlank { null }
}

/** Final gate before storing a load that is missing non-blocking fields. */
@Composable
fun AddLoadConfirmIncompleteDialog(
    completeness: LoadCompleteness,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_load_confirm_incomplete_title)) },
        text = {
            Text(
                stringResource(
                    R.string.add_load_confirm_incomplete_body,
                    labels(completeness.missingOptional),
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.add_load_confirm_incomplete_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.add_load_confirm_incomplete_edit))
            }
        },
    )
}
