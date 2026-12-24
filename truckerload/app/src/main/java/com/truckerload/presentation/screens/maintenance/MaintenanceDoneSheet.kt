package com.truckerload.presentation.screens.maintenance

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.truckerload.R
import com.truckerload.domain.maintenance.MaintenanceActions
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.presentation.components.rememberSnapshotDirty
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.components.TlTextButton as TextButton

/**
 * "Done" = a service record: date, real odometer (prefilled with the estimate), cost, shop,
 * optional line items and photos, and "Schedule next service". Odometer warnings never block.
 */
@Suppress("LongMethod")
@Composable
internal fun DoneSheet(
    draft: DoneDraft,
    isSaving: Boolean,
    errorKey: String?,
    onDismiss: () -> Unit,
    onChange: ((DoneDraft) -> DoneDraft) -> Unit,
    onSave: () -> Unit,
    onAddPhoto: () -> Unit,
    onRemovePhoto: (String) -> Unit,
) {
    val tc = LocalTruckColors.current
    val metric = DisplayUnits.isMetric
    val entered = DistanceInput.toMiles(draft.odometer, metric)
    val warnings = MaintenanceActions.odometerWarnings(entered, draft.previousMiles, draft.estimateMiles)
    val isDirty = rememberSnapshotDirty(draft.formSnapshot())
    MaintenanceFormSheet(
        isDirty = isDirty,
        title = stringResource(R.string.maintenance_done_title, draft.title),
        isSaving = isSaving,
        onDismiss = onDismiss,
        onSave = onSave,
        saveLabel = stringResource(R.string.maintenance_done_save),
    ) {
        MaintenanceDateField(
            label = stringResource(R.string.maintenance_done_date),
            value = draft.date,
            onPick = { date -> onChange { it.copy(date = date) } },
        )
        MaintenanceTextField(
            value = draft.odometer,
            onValueChange = { value -> onChange { it.copy(odometer = DistanceInput.digits(value)) } },
            label = stringResource(
                if (metric) R.string.maintenance_done_odometer_km else R.string.maintenance_done_odometer,
            ),
            keyboardType = KeyboardType.Decimal,
            supporting = draft.estimateMiles?.let { stringResource(R.string.maintenance_estimate, distanceText(it)) },
        )
        if (MaintenanceActions.OdometerWarning.BELOW_PREVIOUS in warnings) {
            WarningText(
                stringResource(
                    R.string.maintenance_warn_below_previous,
                    distanceText(draft.previousMiles ?: 0L),
                ),
            )
        }
        if (MaintenanceActions.OdometerWarning.FAR_FROM_ESTIMATE in warnings) {
            WarningText(stringResource(R.string.maintenance_warn_far_from_estimate))
        }
        // Always shown, like iOS: with line items the typed cost becomes the visit's first line.
        run {
            MaintenanceTextField(
                value = draft.cost,
                onValueChange = { value -> onChange { it.copy(cost = value.filter(::isAmountChar)) } },
                label = stringResource(R.string.maintenance_done_cost),
                placeholder = stringResource(R.string.maintenance_optional),
                keyboardType = KeyboardType.Decimal,
            )
        }
        MaintenanceTextField(
            value = draft.shop,
            onValueChange = { value -> onChange { it.copy(shop = value) } },
            label = stringResource(R.string.maintenance_done_shop),
            placeholder = stringResource(R.string.maintenance_archive_service_hint),
        )
        if (draft.lines.isEmpty()) {
            TextButton(onClick = { onChange { it.copy(lines = listOf(ArchiveLineDraft())) } }) {
                Text(stringResource(R.string.maintenance_done_add_items))
            }
        } else {
            LineItemsEditor(
                lines = draft.lines,
                onLines = { lines -> onChange { it.copy(lines = lines) } },
                allowEmpty = true,
            )
            Text(
                stringResource(R.string.maintenance_total_value, money(draft.totalMoney().cents)),
                style = MaterialTheme.typography.titleMedium,
                color = tc.AccentExpense,
            )
        }
        DraftPhotos(paths = draft.photoPaths, onAddPhoto = onAddPhoto, onRemovePhoto = onRemovePhoto)
        if (draft.canSchedule) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = draft.scheduleNext,
                    onCheckedChange = { checked -> onChange { it.copy(scheduleNext = checked) } },
                    colors = CheckboxDefaults.colors(checkedColor = tc.AccentPrimary),
                )
                Text(stringResource(R.string.maintenance_schedule_next), color = tc.TextPrimary)
            }
        }
        errorKey?.let { key ->
            Text(errorText(key), color = tc.AccentExpense, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun WarningText(text: String) {
    Text(text, color = LocalTruckColors.current.AccentWarning, style = MaterialTheme.typography.bodySmall)
}

/** "Update odometer": the real reading becomes the base of every estimate from now on. */
@Composable
internal fun OdometerSheet(
    draft: OdometerDraft,
    isSaving: Boolean,
    errorKey: String?,
    onDismiss: () -> Unit,
    onChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    val tc = LocalTruckColors.current
    val isDirty = rememberSnapshotDirty(draft.formSnapshot())
    MaintenanceFormSheet(
        isDirty = isDirty,
        title = stringResource(R.string.maintenance_update_odometer),
        isSaving = isSaving,
        onDismiss = onDismiss,
        onSave = onSave,
    ) {
        Text(
            stringResource(R.string.maintenance_update_odometer_hint),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
        )
        MaintenanceTextField(
            value = draft.value,
            onValueChange = onChange,
            label = odometerLabel(),
            keyboardType = KeyboardType.Decimal,
            supporting = draft.estimateMiles?.let { stringResource(R.string.maintenance_estimate, distanceText(it)) },
        )
        errorKey?.let { key ->
            Text(errorText(key), color = tc.AccentExpense, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun isAmountChar(ch: Char): Boolean = ch.isDigit() || ch == '.' || ch == ','
