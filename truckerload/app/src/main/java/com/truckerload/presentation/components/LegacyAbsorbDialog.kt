package com.truckerload.presentation.components

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.truckerload.R
import com.truckerload.data.local.LegacyDatabaseAbsorb
import com.truckerload.di.UserComponent
import com.truckerload.di.userComponentManager
import com.truckerload.presentation.di.AccountSessionViewModel
import com.truckerload.presentation.theme.LocalTruckColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Asks before absorbing a previous local/offline database into the active cloud account.
 *
 * @param onSessionRebuilt called on the main thread with the rebuilt [UserComponent]
 * after a successful absorb (Room pool was closed during copy).
 */
@Composable
fun LegacyAbsorbDialog(onSessionRebuilt: (UserComponent) -> Unit) {
    val context = LocalContext.current
    val account: AccountSessionViewModel = hiltViewModel()
    val scope = rememberCoroutineScope()
    var visible by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val userId = account.currentUserIdOrNull()

    LaunchedEffect(userId) {
        visible = userId != null && LegacyDatabaseAbsorb.hasPendingPrompt(context, userId)
    }

    if (!visible || userId == null) return
    val tc = LocalTruckColors.current

    AlertDialog(
        onDismissRequest = { /* require explicit Accept / Decline */ },
        properties = DialogProperties(
            dismissOnBackPress = !busy,
            dismissOnClickOutside = !busy,
        ),
        title = { Text(stringResource(R.string.legacy_absorb_title)) },
        text = {
            Column {
                Text(stringResource(R.string.legacy_absorb_message))
                if (busy) {
                    Spacer(modifier = Modifier.height(16.dp))
                    CircularProgressIndicator(color = tc.AccentPrimary)
                }
            }
        },
        confirmButton = {
            TlTextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val (rebuilt, copied) = withContext(Dispatchers.IO) {
                                val manager = context.userComponentManager()
                                manager.endSession()
                                val ok = LegacyDatabaseAbsorb.acceptAndCopy(context, userId)
                                manager.startSession(userId) to ok
                            }
                            onSessionRebuilt(rebuilt)
                            val message = if (copied) {
                                R.string.legacy_absorb_success
                            } else {
                                R.string.legacy_absorb_failed
                            }
                            Toast.makeText(context, context.getString(message), Toast.LENGTH_LONG).show()
                            visible = false
                        } finally {
                            busy = false
                        }
                    }
                },
            ) {
                Text(stringResource(R.string.legacy_absorb_confirm))
            }
        },
        dismissButton = {
            TlTextButton(
                enabled = !busy,
                onClick = {
                    LegacyDatabaseAbsorb.decline(context, userId)
                    visible = false
                },
            ) {
                Text(stringResource(R.string.legacy_absorb_dismiss))
            }
        },
    )
}
