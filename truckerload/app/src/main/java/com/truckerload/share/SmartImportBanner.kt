package com.truckerload.share

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.share.ShareImportCatalog
import com.truckerload.domain.share.ShareImportType
import com.truckerload.presentation.MainActivity
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.theme.LocalTruckColors

/**
 * Pill on a pre-filled form: "Detected: Paycheck · Change".
 * Change re-hands the staged file to another journal. Nothing is saved until Save.
 */
@Composable
fun SmartImportBanner(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember { ShareOnceStore(context) }
    val meta = remember { store.peekBanner() } ?: return
    var picking by remember { mutableStateOf(false) }
    val tc = LocalTruckColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(tc.CardBackground)
            .clickable { picking = true }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(
                R.string.smart_banner_detected,
                stringResource(shareTypeLabelRes(meta.type)),
            ),
            style = MaterialTheme.typography.labelLarge,
            color = tc.TextPrimary,
        )
        Text(
            text = stringResource(R.string.smart_preview_change),
            style = MaterialTheme.typography.labelLarge,
            color = tc.AccentPrimary,
        )
    }
    if (picking) {
        SmartImportTypeDialog(
            selected = meta.type,
            files = meta.files,
            onPick = { type ->
                picking = false
                reroute(context, store, type, meta.files)
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun SmartImportTypeDialog(
    selected: ShareImportType,
    files: List<ShareKeptFile>,
    onPick: (ShareImportType) -> Unit,
    onDismiss: () -> Unit,
) {
    val rows = SharePickerRows.rows(files)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.smart_banner_change_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                rows.filter { it.enabled }.forEach { row ->
                    Text(
                        text = stringResource(shareTypeLabelRes(row.type)),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (row.type == selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onBackground
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(
                                selected = row.type == selected,
                                role = Role.Button,
                                onClick = { onPick(row.type) },
                            )
                            .padding(vertical = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TlTextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

private fun reroute(context: Context, store: ShareOnceStore, type: ShareImportType, files: List<ShareKeptFile>) {
    val plan = ShareHandoffPlan.plan(type, files) ?: return
    store.saveHandoff(plan.first, plan.second, type)
    val route = ShareImportCatalog.routeToken(plan.first)
    context.startActivity(
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_ROUTE, route)
        },
    )
}
