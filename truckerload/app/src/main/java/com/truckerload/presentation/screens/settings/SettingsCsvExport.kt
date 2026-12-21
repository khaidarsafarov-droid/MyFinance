package com.truckerload.presentation.screens.settings

import android.content.res.Resources
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.presentation.components.PdfPreviewRequest
import com.truckerload.presentation.components.PdfSharePreviewSheet
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.pdf.PdfShareFiles
import java.io.File
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton

/**
 * Result of the Settings "Export to CSV" row: the row now exports directly. Success opens a
 * dialog with the file; errors go to the Settings snackbar.
 */
@Composable
internal fun SettingsCsvExportResult(settingsViewModel: SettingsViewModel) {
    val tc = LocalTruckColors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val showMessage = LocalSettingsMessage.current
    val exportState by settingsViewModel.exportState.collectAsStateWithLifecycle()
    var exported by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(exportState) {
        when (val state = exportState) {
            is SettingsViewModel.ExportState.Success -> {
                exported = state.file
                settingsViewModel.resetExportState()
            }

            is SettingsViewModel.ExportState.Error -> {
                showMessage(csvExportErrorMessage(resources, state.message))
                settingsViewModel.resetExportState()
            }

            else -> Unit
        }
    }

    val file = exported ?: return
    if (file.extension.equals("pdf", ignoreCase = true)) {
        PdfSharePreviewSheet(
            request = PdfPreviewRequest(
                file = file,
                title = stringResource(R.string.pdf_all_loads_title),
                subject = file.nameWithoutExtension,
            ),
            onDismiss = { exported = null },
            onShare = { PdfShareFiles.sharePdf(context, file, subject = file.nameWithoutExtension) },
        )
        return
    }
    AlertDialog(
        onDismissRequest = { exported = null },
        title = { Text(stringResource(R.string.export_actions_title), color = tc.TextPrimary) },
        text = { Text(stringResource(R.string.export_loads_success, file.name), color = tc.TextSecondary) },
        confirmButton = {
            Button(
                onClick = {
                    settingsViewModel.shareExport(file, context)
                    exported = null
                },
            ) {
                Text(stringResource(R.string.share))
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    settingsViewModel.openExportsFolder(file, context)
                    exported = null
                },
            ) {
                Text(stringResource(R.string.open_folder))
            }
        },
    )
}

internal fun csvExportErrorMessage(resources: Resources, code: String): String = when (code) {
    SettingsViewModel.ERROR_NO_LOADS -> resources.getString(R.string.no_loads_to_export)
    else -> resources.getString(R.string.export_loads_error, code)
}
