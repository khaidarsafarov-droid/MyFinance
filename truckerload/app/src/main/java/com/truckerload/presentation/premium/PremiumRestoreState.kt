package com.truckerload.presentation.premium

import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.truckerload.R
import com.truckerload.data.premium.PremiumRestoreResult
import com.truckerload.presentation.components.TlTextButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Restore purchases with visible progress and a result message (GB-137 area 6 #3). */
@Stable
class PremiumRestoreState internal constructor(private val start: (PremiumRestoreState) -> Unit) {
    var running by mutableStateOf(false)
        internal set

    fun restore() {
        if (!running) start(this)
    }
}

internal fun restoreMessage(result: PremiumRestoreResult): Int = when (result) {
    PremiumRestoreResult.ACTIVE -> R.string.premium_restore_active
    PremiumRestoreResult.NOT_FOUND -> R.string.premium_restore_not_found
    PremiumRestoreResult.OFFLINE -> R.string.premium_restore_offline
}

@Composable
fun rememberPremiumRestore(): PremiumRestoreState {
    val access = rememberPremiumAccess()
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    return remember(access) {
        PremiumRestoreState { state ->
            state.running = true
            scope.launch {
                val result = runCatching { access.restore() }.getOrDefault(PremiumRestoreResult.OFFLINE)
                // Toasts need a Looper thread; the restore call may resume elsewhere.
                withContext(Dispatchers.Main) {
                    state.running = false
                    Toast.makeText(context, resources.getString(restoreMessage(result)), Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

@Composable
fun PremiumRestoreButton(modifier: Modifier = Modifier) {
    val restore = rememberPremiumRestore()
    TlTextButton(onClick = restore::restore, enabled = !restore.running, modifier = modifier.fillMaxWidth()) {
        Text(
            stringResource(
                if (restore.running) R.string.premium_restore_checking else R.string.premium_restore,
            ),
        )
    }
}
