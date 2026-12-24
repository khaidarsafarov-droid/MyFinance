package com.truckerload.presentation.screens.maintenance

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.maintenance.MaintenanceCategory
import com.truckerload.presentation.components.rememberSnapshotDirty
import com.truckerload.presentation.theme.AppFilterChip
import com.truckerload.presentation.theme.LocalTruckColors
import java.util.Locale

/** Add / edit a service visit: shop, date, odometer, category, line items and photos. */
@Composable
internal fun VisitSheet(
    draft: ArchiveDraft,
    isSaving: Boolean,
    errorKey: String?,
    onDismiss: () -> Unit,
    onChange: ((ArchiveDraft) -> ArchiveDraft) -> Unit,
    onSave: () -> Unit,
    onAddPhoto: () -> Unit,
    onRemovePhoto: (String) -> Unit,
) {
    val tc = LocalTruckColors.current
    val isDirty = rememberSnapshotDirty(draft.formSnapshot())
    MaintenanceFormSheet(
        isDirty = isDirty,
        title = stringResource(
            if (draft.isEditing) R.string.maintenance_edit_archive_title else R.string.maintenance_add_archive_title,
        ),
        isSaving = isSaving,
        onDismiss = onDismiss,
        onSave = onSave,
    ) {
        Text(
            text = stringResource(R.string.maintenance_edit_receipt_hint),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
        )
        MaintenanceTextField(
            value = draft.serviceName,
            onValueChange = { value -> onChange { it.copy(serviceName = value) } },
            label = stringResource(R.string.maintenance_archive_service),
            placeholder = stringResource(R.string.maintenance_archive_service_hint),
        )
        MaintenanceDateField(
            label = stringResource(R.string.maintenance_archive_when),
            value = draft.serviceDate,
            onPick = { date -> onChange { it.copy(serviceDate = date) } },
        )
        MaintenanceTextField(
            value = draft.odometer,
            onValueChange = { value -> onChange { it.copy(odometer = DistanceInput.digits(value)) } },
            label = odometerLabel(),
            placeholder = stringResource(R.string.maintenance_optional),
            keyboardType = KeyboardType.Decimal,
        )
        CategoryPicker(selected = draft.category, onSelect = { cat -> onChange { it.copy(category = cat) } })
        LineItemsEditor(lines = draft.lines, onLines = { lines -> onChange { it.copy(lines = lines) } })
        if (!draft.isEditing) {
            DraftPhotos(paths = draft.photoPaths, onAddPhoto = onAddPhoto, onRemovePhoto = onRemovePhoto)
        }
        Text(
            text = stringResource(
                R.string.maintenance_lines_total,
                String.format(Locale.US, "%,.2f", draft.lineTotal()),
            ),
            style = MaterialTheme.typography.titleMedium,
            color = tc.AccentExpense,
        )
        errorKey?.let { key ->
            Text(errorText(key), color = tc.AccentExpense, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun CategoryPicker(selected: MaintenanceCategory, onSelect: (MaintenanceCategory) -> Unit) {
    val tc = LocalTruckColors.current
    Text(
        stringResource(R.string.maintenance_category),
        style = MaterialTheme.typography.labelMedium,
        color = tc.TextSecondary,
    )
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MaintenanceCategory.entries.forEach { category ->
            AppFilterChip(
                selected = category == selected,
                onClick = { onSelect(category) },
                label = { Text(categoryLabel(category)) },
            )
        }
    }
}

@Composable
internal fun categoryLabel(category: MaintenanceCategory): String = stringResource(
    when (category) {
        MaintenanceCategory.OIL -> R.string.maintenance_category_oil
        MaintenanceCategory.TIRES -> R.string.maintenance_category_tires
        MaintenanceCategory.INSPECTION -> R.string.maintenance_category_inspection
        MaintenanceCategory.REPAIR -> R.string.maintenance_category_repair
        MaintenanceCategory.OTHER -> R.string.maintenance_category_other
    },
)
