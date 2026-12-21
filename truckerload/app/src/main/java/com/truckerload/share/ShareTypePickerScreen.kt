package com.truckerload.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.share.ShareImportType

@Composable
internal fun ShareTypePickerScreen(
    rows: List<SharePickerRow>,
    selected: ShareImportType?,
    fileLabel: String,
    showXlsHint: Boolean,
    looksLike: ShareImportType? = null,
    onSelect: (ShareImportType) -> Unit,
    onImport: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PickerIntro(fileLabel = fileLabel, showXlsHint = showXlsHint, looksLike = looksLike)
        Spacer(modifier = Modifier.height(12.dp))
        rows.forEach { row ->
            TypeRow(row = row, selected = selected == row.type, onSelect = onSelect)
        }
        Spacer(modifier = Modifier.height(16.dp))
        PickerActions(importEnabled = selected != null, onImport = onImport, onCancel = onCancel)
    }
}

@Composable
private fun PickerIntro(fileLabel: String, showXlsHint: Boolean, looksLike: ShareImportType?) {
    Text(
        text = stringResource(R.string.share_type_picker_title),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.share_type_picker_body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (fileLabel.isNotBlank()) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = fileLabel,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    if (showXlsHint) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.share_type_xls_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (looksLike != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(
                R.string.smart_picker_looks_like,
                stringResource(shareTypeLabelRes(looksLike)),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun PickerActions(importEnabled: Boolean, onImport: () -> Unit, onCancel: () -> Unit) {
    Button(
        onClick = onImport,
        enabled = importEnabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Text(text = stringResource(R.string.share_type_picker_import), textAlign = TextAlign.Center)
    }
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedButton(
        onClick = onCancel,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Text(text = stringResource(R.string.common_cancel), textAlign = TextAlign.Center)
    }
}

@Composable
private fun TypeRow(row: SharePickerRow, selected: Boolean, onSelect: (ShareImportType) -> Unit) {
    val label = stringResource(shareTypeLabelRes(row.type))
    val unavailable = stringResource(R.string.share_type_unavailable)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(
                selected = selected,
                enabled = row.enabled,
                role = Role.RadioButton,
                onClick = { onSelect(row.type) },
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            enabled = row.enabled,
        )
        Column(modifier = Modifier.padding(start = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (row.enabled) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                },
            )
            if (!row.enabled) {
                Text(
                    text = unavailable,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                )
            }
        }
    }
}

internal fun shareTypeLabelRes(type: ShareImportType): Int = when (type) {
    ShareImportType.LOAD -> R.string.scan_category_load
    ShareImportType.DIESEL -> R.string.scan_category_diesel
    ShareImportType.DEF -> R.string.sync_receipt_btn_def
    ShareImportType.PAYCHECK -> R.string.scan_category_paycheck
    ShareImportType.RATE_CONFIRMATION -> R.string.share_type_rate_confirmation
    ShareImportType.EXPENSES -> R.string.misc_expense_title
    ShareImportType.MAINTENANCE -> R.string.maintenance_title
    ShareImportType.TRUCK -> R.string.scan_category_truck
    ShareImportType.OTHER -> R.string.scan_category_other
}
