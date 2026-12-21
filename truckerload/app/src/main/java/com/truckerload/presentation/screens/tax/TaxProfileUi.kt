@file:Suppress("ktlint", "MaxLineLength")

package com.truckerload.presentation.screens.tax

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import com.truckerload.presentation.motion.DepthModalBottomSheet
import androidx.compose.material3.RadioButton
import com.truckerload.presentation.motion.AppSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.money.Money
import com.truckerload.domain.tax.DriverType
import com.truckerload.domain.tax.FilingStatus
import com.truckerload.presentation.components.TlButton
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.FinanceCockpitColors
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat

@StringRes
internal fun DriverType.shortLabel(): Int = when (this) {
    DriverType.OWNER_OPERATOR_LEASED -> R.string.tax_driver_leased_short
    DriverType.OWNER_OPERATOR_AUTHORITY -> R.string.tax_driver_authority_short
    DriverType.COMPANY_W2 -> R.string.tax_driver_w2_short
}

@StringRes
private fun DriverType.label(): Int = when (this) {
    DriverType.OWNER_OPERATOR_LEASED -> R.string.tax_driver_leased
    DriverType.OWNER_OPERATOR_AUTHORITY -> R.string.tax_driver_authority
    DriverType.COMPANY_W2 -> R.string.tax_driver_w2
}

@StringRes
private fun DriverType.hint(): Int = when (this) {
    DriverType.OWNER_OPERATOR_LEASED -> R.string.tax_driver_leased_hint
    DriverType.OWNER_OPERATOR_AUTHORITY -> R.string.tax_driver_authority_hint
    DriverType.COMPANY_W2 -> R.string.tax_driver_w2_hint
}

@StringRes
internal fun FilingStatus.label(): Int = when (this) {
    FilingStatus.SINGLE -> R.string.tax_filing_single
    FilingStatus.MARRIED_JOINT -> R.string.tax_filing_mfj
    FilingStatus.HEAD_OF_HOUSEHOLD -> R.string.tax_filing_hoh
}

internal fun money(cents: Long): String = MoneyFormat.formatCurrency(Money(cents))

/** Header chip "1099 leased · Single ▾" that opens [TaxProfileSheet]. */
@Composable
internal fun TaxProfileChip(driverType: DriverType, filingStatus: FilingStatus, onClick: () -> Unit) {
    val tc = LocalTruckColors.current
    AssistChip(
        onClick = onClick,
        label = {
            Text(
                stringResource(
                    R.string.tax_profile_chip,
                    stringResource(driverType.shortLabel()),
                    stringResource(filingStatus.label()),
                ) + " ▾",
                color = tc.TextPrimary,
            )
        },
        modifier = Modifier.heightIn(min = 44.dp),
        border = BorderStroke(1.dp, FinanceCockpitColors.SalaryAccent.copy(alpha = 0.5f)),
        colors = AssistChipDefaults.assistChipColors(containerColor = tc.CardBackground),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TaxProfileSheet(
    driverType: DriverType,
    inferred: Boolean,
    filingStatus: FilingStatus,
    onDriverType: (DriverType) -> Unit,
    onFilingStatus: (FilingStatus) -> Unit,
    onDismiss: () -> Unit,
    extraContent: @Composable ColumnScope.() -> Unit = {},
) {
    val tc = LocalTruckColors.current
    DepthModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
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
                stringResource(R.string.tax_profile_title),
                style = MaterialTheme.typography.titleLarge,
                color = tc.TextPrimary,
            )
            Text(
                stringResource(R.string.tax_profile_driver_type),
                style = MaterialTheme.typography.titleSmall,
                color = tc.TextPrimary,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (inferred) {
                Text(
                    stringResource(R.string.tax_profile_inferred),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.TextSecondary,
                )
            }
            DriverType.entries.forEach { type ->
                ProfileRadioRow(
                    title = stringResource(type.label()),
                    subtitle = stringResource(type.hint()),
                    selected = type == driverType && !inferred,
                    onClick = { onDriverType(type) },
                )
            }
            FilingStatusSection(filingStatus, onFilingStatus)
            extraContent()
            TlButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text(stringResource(R.string.tax_profile_done))
            }
        }
    }
}

@Composable
private fun FilingStatusSection(filingStatus: FilingStatus, onFilingStatus: (FilingStatus) -> Unit) {
    val tc = LocalTruckColors.current
    Text(
        stringResource(R.string.tax_profile_filing_status),
        style = MaterialTheme.typography.titleSmall,
        color = tc.TextPrimary,
        modifier = Modifier.padding(top = 12.dp),
    )
    FilingStatus.entries.forEach { status ->
        ProfileRadioRow(
            title = stringResource(status.label()),
            subtitle = null,
            selected = status == filingStatus,
            onClick = { onFilingStatus(status) },
        )
    }
}

@Composable
internal fun ProfileRadioRow(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) {
    val tc = LocalTruckColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(modifier = Modifier.padding(start = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = tc.TextPrimary)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary)
            }
        }
    }
}

@Composable
internal fun ProfileCheckRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val tc = LocalTruckColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, onValueChange = onCheckedChange, role = Role.Checkbox),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = tc.TextPrimary, modifier = Modifier.padding(start = 8.dp))
    }
}

/** Gold warning when paychecks have no gross: net is never used silently. */
@Composable
internal fun MissingGrossBanner(count: Int, netCents: Long, allowNet: Boolean, onAllowNet: (Boolean) -> Unit) {
    val tc = LocalTruckColors.current
    BentoGlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = FinanceCockpitColors.SalaryAccent.copy(alpha = 0.8f),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "⚠ " + stringResource(R.string.tax_missing_gross_title, count, money(netCents)),
                style = MaterialTheme.typography.titleSmall,
                color = FinanceCockpitColors.SalaryAccent,
            )
            Text(
                stringResource(R.string.tax_missing_gross_body),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    stringResource(R.string.tax_missing_gross_toggle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tc.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                AppSwitch(checked = allowNet, onCheckedChange = onAllowNet)
            }
            if (!allowNet) {
                Text(
                    stringResource(R.string.tax_missing_gross_excluded),
                    style = MaterialTheme.typography.labelSmall,
                    color = tc.TextLabel,
                )
            }
        }
    }
}

/** Company W-2: paycheck summary and out-of-pocket total, no Schedule C / SE estimate. */
@Composable
internal fun W2SummaryCard(grossCents: Long, netCents: Long, outOfPocketCents: Long) {
    val tc = LocalTruckColors.current
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.tax_w2_note),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
            )
            Text(
                stringResource(R.string.tax_w2_gross, money(grossCents)),
                style = MaterialTheme.typography.titleMedium,
                color = FinanceCockpitColors.SalaryAccent,
            )
            Text(
                stringResource(R.string.tax_w2_net, money(netCents)),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.TextPrimary,
            )
            Text(
                stringResource(R.string.tax_w2_oop, money(outOfPocketCents)),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.TextPrimary,
            )
            Text(
                stringResource(R.string.tax_w2_oop_hint),
                style = MaterialTheme.typography.labelSmall,
                color = tc.TextLabel,
            )
        }
    }
}
