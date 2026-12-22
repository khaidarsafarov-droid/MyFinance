@file:Suppress("ktlint")

package com.truckerload.presentation.screens.tax

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import com.truckerload.presentation.components.TlModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.truckerload.R
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import com.truckerload.domain.tax.AccountantExportSection
import com.truckerload.utils.AccountantExportFormat
import com.truckerload.presentation.components.TlButton
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.UiDimens

@Suppress("LongMethod")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaxSendDataSheet(
    year: Int,
    exporting: Boolean,
    onDismiss: () -> Unit,
    onSend: (Set<AccountantExportSection>, AccountantExportFormat) -> Unit,
) {
    val tc = LocalTruckColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var format by remember { mutableStateOf(AccountantExportFormat.PDF) }
    var allTogether by remember { mutableStateOf(true) }
    var loads by remember { mutableStateOf(true) }
    var diesel by remember { mutableStateOf(true) }
    var perDiem by remember { mutableStateOf(true) }
    var maintenance by remember { mutableStateOf(true) }
    var other by remember { mutableStateOf(true) }

    fun syncFromAll(checked: Boolean) {
        allTogether = checked
        loads = checked
        diesel = checked
        perDiem = checked
        maintenance = checked
        other = checked
    }

    fun syncIndividual() {
        allTogether = loads && diesel && perDiem && maintenance && other
    }

    val selection: Set<AccountantExportSection> = when {
        allTogether -> setOf(AccountantExportSection.ALL)
        else -> buildSet {
            if (loads) add(AccountantExportSection.LOADS)
            if (diesel) add(AccountantExportSection.DIESEL)
            if (perDiem) add(AccountantExportSection.PER_DIEM)
            if (maintenance) add(AccountantExportSection.MAINTENANCE)
            if (other) add(AccountantExportSection.OTHER_EXPENSES)
        }
    }
    val canSend = allTogether || selection.isNotEmpty()

    TlModalBottomSheet(
        onDismissRequest = { if (!exporting) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.tax_send_title),
                style = MaterialTheme.typography.titleLarge,
                color = tc.TextPrimary,
            )
            Text(
                text = stringResource(R.string.tax_send_subtitle, year),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.TextSecondary,
                modifier = Modifier.padding(bottom = 8.dp),
            )

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            ) {
                val options = listOf(
                    AccountantExportFormat.PDF to stringResource(R.string.tax_send_format_pdf),
                    AccountantExportFormat.EXCEL to stringResource(R.string.tax_send_format_excel),
                )
                options.forEachIndexed { index, (item, label) ->
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                        onClick = { if (!exporting) format = item },
                        selected = format == item,
                        enabled = !exporting,
                    ) {
                        Text(label)
                    }
                }
            }

            Text(
                text = stringResource(R.string.tax_send_what_label),
                style = MaterialTheme.typography.titleSmall,
                color = tc.TextPrimary,
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
            )

            SectionCheckRow(
                label = stringResource(R.string.tax_send_section_all),
                checked = allTogether,
                enabled = !exporting,
                onCheckedChange = { syncFromAll(it) },
            )
            SectionCheckRow(
                label = stringResource(R.string.tax_send_section_loads),
                checked = loads,
                enabled = !exporting,
                onCheckedChange = {
                    allTogether = false
                    loads = it
                    syncIndividual()
                },
            )
            SectionCheckRow(
                label = stringResource(R.string.tax_send_section_diesel),
                checked = diesel,
                enabled = !exporting,
                onCheckedChange = {
                    allTogether = false
                    diesel = it
                    syncIndividual()
                },
            )
            SectionCheckRow(
                label = stringResource(R.string.tax_send_section_per_diem),
                checked = perDiem,
                enabled = !exporting,
                onCheckedChange = {
                    allTogether = false
                    perDiem = it
                    syncIndividual()
                },
            )
            SectionCheckRow(
                label = stringResource(R.string.tax_send_section_maintenance),
                checked = maintenance,
                enabled = !exporting,
                onCheckedChange = {
                    allTogether = false
                    maintenance = it
                    syncIndividual()
                },
            )
            SectionCheckRow(
                label = stringResource(R.string.tax_send_section_other),
                checked = other,
                enabled = !exporting,
                onCheckedChange = {
                    allTogether = false
                    other = it
                    syncIndividual()
                },
            )

            if (!canSend) {
                Text(
                    text = stringResource(R.string.tax_send_nothing_selected),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tc.AccentExpense,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                )
            }
            Text(
                text = stringResource(R.string.tax_send_apps_hint),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
                modifier = Modifier.padding(top = if (canSend) 12.dp else 4.dp, bottom = 8.dp),
            )

            TlButton(
                onClick = { onSend(selection, format) },
                modifier = Modifier.fillMaxWidth(),
                enabled = canSend && !exporting,
            ) {
                if (exporting) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(18.dp),
                        strokeWidth = 2.dp,
                        color = androidx.compose.material3.LocalContentColor.current,
                    )
                }
                Text(
                    if (exporting) {
                        stringResource(R.string.tax_send_preparing)
                    } else {
                        stringResource(R.string.tax_send_action)
                    },
                )
            }
        }
    }
}

@Composable
private fun SectionCheckRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val tc = LocalTruckColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = UiDimens.TouchTarget)
            .clickable(
                enabled = enabled,
                role = Role.Checkbox,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) tc.TextPrimary else tc.TextLabel,
            modifier = Modifier.weight(1f),
        )
    }
}
