package com.truckerload.share

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.share.SharedImportCatalog
import com.truckerload.domain.share.SharedImportKind
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppTypography
import com.truckerload.presentation.theme.LocalBrandPalette

private val CardShape = RoundedCornerShape(16.dp)

@Composable
internal fun ShareImportPicker(
    fileName: String,
    selected: SharedImportKind?,
    formatRejected: Boolean,
    onSelect: (SharedImportKind) -> Unit,
    onContinue: () -> Unit,
    onCancel: () -> Unit,
) {
    val brand = LocalBrandPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(brand.page)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ShareImportPickerHeader(fileName)
        SharedImportCatalogKinds.forEach { kind ->
            ShareImportKindRow(
                kind = kind,
                picked = kind == selected,
                onSelect = { onSelect(kind) },
            )
        }
        if (formatRejected) {
            Text(
                text = stringResource(R.string.share_kind_format_rejected),
                style = AppTypography.Caption,
                color = brand.textPrimary,
            )
        }
        ShareImportPickerActions(continueEnabled = selected != null, onContinue = onContinue, onCancel = onCancel)
    }
}

@Composable
private fun ShareImportPickerHeader(fileName: String) {
    val brand = LocalBrandPalette.current
    Text(
        text = stringResource(R.string.share_kind_picker_title),
        style = AppTypography.ScreenTitle,
        color = brand.textPrimary,
        modifier = Modifier.semantics { heading() },
    )
    Text(
        text = stringResource(R.string.share_kind_picker_body),
        style = AppTypography.Body,
        color = brand.textSecondary,
    )
    if (fileName.isNotBlank()) {
        Text(
            text = fileName,
            style = AppTypography.Caption,
            color = brand.primary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ShareImportPickerActions(continueEnabled: Boolean, onContinue: () -> Unit, onCancel: () -> Unit) {
    val brand = LocalBrandPalette.current
    Button(
        onClick = onContinue,
        enabled = continueEnabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = brand.primary,
            contentColor = brand.onPrimary,
            disabledContainerColor = brand.container,
            disabledContentColor = brand.textSecondary,
        ),
    ) {
        Text(stringResource(R.string.permission_rationale_continue))
    }
    OutlinedButton(
        onClick = onCancel,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    ) {
        Text(stringResource(R.string.share_import_done))
    }
}

@Composable
private fun ShareImportKindRow(kind: SharedImportKind, picked: Boolean, onSelect: () -> Unit) {
    val brand = LocalBrandPalette.current
    val shape = CardShape
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .border(
                width = if (picked) 2.dp else 1.dp,
                color = if (picked) brand.primary else brand.cardBorder,
                shape = shape,
            )
            .background(brand.card)
            .clickable(role = Role.RadioButton, onClick = onSelect)
            .semantics { selected = picked }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = shareKindIcon(kind),
            contentDescription = null,
            tint = if (picked) brand.primary else brand.textSecondary,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(shareKindTitle(kind)),
                style = AppTypography.CardRoute,
                color = brand.textPrimary,
            )
            Text(
                text = stringResource(shareKindDetail(kind)),
                style = AppTypography.Caption,
                color = brand.textSecondary,
            )
        }
    }
}

private val SharedImportCatalogKinds = SharedImportCatalog.kinds

internal fun shareKindTitle(kind: SharedImportKind): Int = when (kind) {
    SharedImportKind.LOAD -> R.string.scan_category_load
    SharedImportKind.RATE_CONFIRMATION -> R.string.share_kind_rate_title
    SharedImportKind.DIESEL -> R.string.scan_category_diesel
    SharedImportKind.PAYCHECK -> R.string.scan_category_paycheck
    SharedImportKind.MAINTENANCE -> R.string.maintenance_title
    SharedImportKind.EXPENSE -> R.string.misc_expense_title
}

internal fun shareKindDetail(kind: SharedImportKind): Int = when (kind) {
    SharedImportKind.LOAD -> R.string.share_kind_load_detail
    SharedImportKind.RATE_CONFIRMATION -> R.string.share_kind_rate_detail
    SharedImportKind.DIESEL -> R.string.share_kind_diesel_detail
    SharedImportKind.PAYCHECK -> R.string.share_kind_paycheck_detail
    SharedImportKind.MAINTENANCE -> R.string.share_kind_maintenance_detail
    SharedImportKind.EXPENSE -> R.string.share_kind_expense_detail
}

internal fun shareKindIcon(kind: SharedImportKind): ImageVector = when (kind) {
    SharedImportKind.LOAD -> AppIcons.LocalShipping
    SharedImportKind.RATE_CONFIRMATION -> AppIcons.DocumentScanner
    SharedImportKind.DIESEL -> AppIcons.LocalGasStation
    SharedImportKind.PAYCHECK -> AppIcons.Payments
    SharedImportKind.MAINTENANCE -> AppIcons.Build
    SharedImportKind.EXPENSE -> AppIcons.Receipt
}
