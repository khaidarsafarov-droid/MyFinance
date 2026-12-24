package com.truckerload.presentation.screens.maintenance

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.truckerload.R
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.presentation.components.rememberSnapshotDirty
import com.truckerload.presentation.theme.LocalTruckColors

/**
 * Add / edit reminder. Repeat is explicit in miles and/or days (both optional); with both the
 * reminder is due by whichever comes first. The mileage target is last-service odometer + miles.
 */
@Suppress("LongMethod")
@Composable
internal fun TaskSheet(
    draft: TaskDraft,
    isSaving: Boolean,
    errorKey: String?,
    onDismiss: () -> Unit,
    onChange: ((TaskDraft) -> TaskDraft) -> Unit,
    onSave: () -> Unit,
) {
    val tc = LocalTruckColors.current
    val metric = DisplayUnits.isMetric
    val isDirty = rememberSnapshotDirty(draft.formSnapshot())
    MaintenanceFormSheet(
        isDirty = isDirty,
        title = stringResource(
            if (draft.isEditing) R.string.maintenance_edit_task_title else R.string.maintenance_add_task_title,
        ),
        isSaving = isSaving,
        onDismiss = onDismiss,
        onSave = onSave,
    ) {
        MaintenanceTextField(
            value = draft.title,
            onValueChange = { value -> onChange { it.copy(title = value) } },
            label = stringResource(R.string.maintenance_field_title),
            placeholder = stringResource(R.string.maintenance_field_title_hint),
        )
        MaintenanceDateField(
            label = stringResource(R.string.maintenance_last_service_date),
            value = draft.startDate,
            onPick = { date -> onChange { it.copy(startDate = date, dueDate = "") } },
        )
        MaintenanceTextField(
            value = draft.odometerAtStart,
            onValueChange = { value -> onChange { it.copy(odometerAtStart = DistanceInput.digits(value)) } },
            label = stringResource(
                if (metric) R.string.maintenance_current_odometer_km else R.string.maintenance_current_odometer,
            ),
            keyboardType = KeyboardType.Decimal,
        )
        Text(
            stringResource(R.string.maintenance_repeat_hint),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
        )
        MaintenanceTextField(
            value = draft.intervalMiles,
            onValueChange = { value -> onChange { it.copy(intervalMiles = DistanceInput.digits(value)) } },
            label = stringResource(if (metric) R.string.maintenance_every_km else R.string.maintenance_every_miles),
            placeholder = stringResource(R.string.maintenance_optional),
            keyboardType = KeyboardType.Decimal,
            supporting = nextTargetText(draft, metric),
        )
        MaintenanceTextField(
            value = draft.intervalDays,
            onValueChange = { value ->
                onChange {
                    it.copy(intervalDays = value.filter { ch -> ch.isDigit() }.take(MAX_DAYS_DIGITS), dueDate = "")
                }
            },
            label = stringResource(R.string.maintenance_every_days),
            placeholder = stringResource(R.string.maintenance_optional),
            keyboardType = KeyboardType.Number,
        )
        MaintenanceDateField(
            label = stringResource(R.string.maintenance_due_date),
            value = draft.effectiveDueDate().orEmpty(),
            placeholder = stringResource(R.string.maintenance_optional),
            onPick = { date -> onChange { it.copy(dueDate = date) } },
        )
        if (draft.intervalMiles.isNotBlank() && draft.effectiveDueDate() != null) {
            Text(
                stringResource(R.string.maintenance_whichever_first),
                style = MaterialTheme.typography.bodySmall,
                color = tc.AccentPrimary,
            )
        }
        errorKey?.let { key ->
            Text(errorText(key), color = tc.AccentExpense, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun nextTargetText(draft: TaskDraft, metric: Boolean): String? {
    val miles = DistanceInput.toMiles(draft.intervalMiles, metric)?.takeIf { it > 0L } ?: return null
    val base = DistanceInput.toMiles(draft.odometerAtStart, metric)?.takeIf { it > 0L } ?: return null
    return stringResource(R.string.maintenance_next_due_at, distanceText(base + miles))
}

private const val MAX_DAYS_DIGITS = 4
