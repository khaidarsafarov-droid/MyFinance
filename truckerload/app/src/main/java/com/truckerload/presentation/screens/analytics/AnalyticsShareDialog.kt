package com.truckerload.presentation.screens.analytics

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.components.TlTextButton as TextButton
import com.truckerload.presentation.components.dialogAboveIme
import com.truckerload.presentation.components.dialogBodyScroll
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.AnalyticsShareFormat

@Suppress("LongMethod")
@Composable
fun AnalyticsShareDialog(
    givenName: String,
    familyName: String,
    onDismiss: () -> Unit,
    onPick: (AnalyticsShareFormat, String, String) -> Unit,
) {
    val tc = LocalTruckColors.current
    var given by remember(givenName) { mutableStateOf(givenName) }
    var family by remember(familyName) { mutableStateOf(familyName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.dialogAboveIme(),
        title = { Text(stringResource(R.string.analytics_share_title)) },
        text = {
            Column(modifier = Modifier.dialogBodyScroll()) {
                Text(
                    text = stringResource(R.string.analytics_share_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tc.TextSecondary,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                OutlinedTextField(
                    value = given,
                    onValueChange = { given = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.analytics_share_given_name)) },
                    colors = AppTextFieldDefaults.outlined(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = family,
                    onValueChange = { family = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.analytics_share_family_name)) },
                    colors = AppTextFieldDefaults.outlined(),
                )
                Text(
                    text = stringResource(R.string.analytics_share_name_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.TextSecondary,
                    modifier = Modifier.padding(top = 6.dp, bottom = 8.dp),
                )
                OutlinedButton(
                    onClick = { onPick(AnalyticsShareFormat.TEXT, given, family) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.analytics_share_as_text))
                }
                Text(
                    text = stringResource(R.string.analytics_share_as_text_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.TextSecondary,
                    modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                )
                OutlinedButton(
                    onClick = { onPick(AnalyticsShareFormat.CSV, given, family) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.analytics_share_as_csv))
                }
                Text(
                    text = stringResource(R.string.analytics_share_as_csv_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.TextSecondary,
                    modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                )
                Button(
                    onClick = { onPick(AnalyticsShareFormat.PDF, given, family) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.analytics_share_as_pdf))
                }
                Text(
                    text = stringResource(R.string.analytics_share_as_pdf_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.TextSecondary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}
