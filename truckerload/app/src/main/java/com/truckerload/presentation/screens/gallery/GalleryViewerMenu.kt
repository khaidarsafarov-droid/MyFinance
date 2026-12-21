package com.truckerload.presentation.screens.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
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
import com.truckerload.domain.model.ScanDocumentCategory
import com.truckerload.presentation.components.OriginAnchoredMenu
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.screens.scanner.labelRes
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.components.TlTextButton as TextButton

/** ⋯ menu in the viewer: Move to load, and on scans the document type (same as iOS). */
@Composable
internal fun GalleryViewerMoreMenu(onMove: (() -> Unit)?, onDocumentType: (() -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(
            AppIcons.MoreVert,
            contentDescription = stringResource(R.string.gallery_more),
            tint = LocalBrandPalette.current.heroText,
        )
    }
    OriginAnchoredMenu(expanded = open, onDismissRequest = { open = false }) {
        if (onMove != null) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.gallery_move_to_load)) },
                leadingIcon = { Icon(AppIcons.ArrowForward, contentDescription = null) },
                onClick = {
                    open = false
                    onMove()
                },
            )
        }
        if (onDocumentType != null) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.gallery_doc_type)) },
                leadingIcon = { Icon(AppIcons.Description, contentDescription = null) },
                onClick = {
                    open = false
                    onDocumentType()
                },
            )
        }
    }
}

/** The scan's document type: one tap picks it and closes the dialog. */
@Suppress("MaxLineLength")
@Composable
internal fun DocumentTypeDialog(current: ScanDocumentCategory, onPick: (ScanDocumentCategory) -> Unit, onDismiss: () -> Unit) {
    val tc = LocalTruckColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.gallery_doc_type), color = tc.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                ScanDocumentCategory.entries.forEach { category ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(
                                selected = category == current,
                                role = Role.RadioButton,
                                onClick = { onPick(category) },
                            )
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = category == current, onClick = null)
                        Text(
                            text = stringResource(category.labelRes()),
                            style = MaterialTheme.typography.bodyLarge,
                            color = tc.TextPrimary,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}
