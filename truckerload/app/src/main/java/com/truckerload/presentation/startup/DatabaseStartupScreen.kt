package com.truckerload.presentation.startup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.components.AdaptiveAlertDialog
import com.truckerload.presentation.components.TlButton
import com.truckerload.presentation.components.TlOutlinedButton
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.theme.BrandPalettes
import com.truckerload.presentation.theme.LocalBrandPalette

/**
 * Midnight & Gold cold start. Shown until [com.truckerload.data.local.DatabaseStartup]
 * leaves Loading, and again when the journal open fails.
 * The column scrolls so a large font cannot push Retry or Recover off the screen.
 */
@Composable
fun DatabaseStartupLoading() {
    MidnightColumn {
        CircularProgressIndicator(color = LocalBrandPalette.current.primary)
        Spacer(modifier = Modifier.height(height = 24.dp))
        Text(
            text = stringResource(R.string.db_startup_loading),
            color = LocalBrandPalette.current.textPrimary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun DatabaseStartupFailed(recoverable: Boolean, onRetry: () -> Unit, onRecover: () -> Unit) {
    MidnightColumn {
        Text(
            text = stringResource(R.string.db_startup_failed_title),
            color = LocalBrandPalette.current.textPrimary,
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(height = 16.dp))
        Text(
            text = stringResource(databaseStartupFailedBody(recoverable)),
            color = LocalBrandPalette.current.textSecondary,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(height = 28.dp))
        StartupActions(recoverable = recoverable, onRetry = onRetry, onRecover = onRecover)
    }
}

/** Blocked copy must not mention Retry. Recoverable copy explains that Retry opens the same journal. */
internal fun databaseStartupFailedBody(recoverable: Boolean): Int = if (recoverable) {
    R.string.p0_01_db_startup_failed_body_recoverable
} else {
    R.string.p0_01_db_startup_failed_body_blocked
}

@Composable
private fun StartupActions(recoverable: Boolean, onRetry: () -> Unit, onRecover: () -> Unit) {
    // GB-137 area 3 #4: Recover replaces the journal file, so it asks first (same as iOS).
    var confirmRecover by rememberSaveable { mutableStateOf(false) }
    val askRecover = { confirmRecover = true }
    if (recoverable) {
        StartupPrimaryButton(label = stringResource(R.string.db_startup_retry), onClick = onRetry)
        Spacer(modifier = Modifier.height(height = 12.dp))
        StartupSecondaryButton(label = stringResource(R.string.db_startup_recover), onClick = askRecover)
    } else {
        StartupPrimaryButton(label = stringResource(R.string.db_startup_recover), onClick = askRecover)
    }
    if (confirmRecover) {
        AdaptiveAlertDialog(
            onDismissRequest = { confirmRecover = false },
            title = { Text(text = stringResource(R.string.db_startup_recover_confirm_title)) },
            text = { Text(text = stringResource(R.string.db_startup_recover_confirm_body)) },
            confirmButton = {
                TlTextButton(
                    onClick = {
                        confirmRecover = false
                        onRecover()
                    },
                ) { Text(text = stringResource(R.string.db_startup_recover)) }
            },
            dismissButton = {
                TlTextButton(onClick = { confirmRecover = false }) {
                    Text(text = stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun MidnightColumn(content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalBrandPalette provides BrandPalettes.Dark) {
        val brand = LocalBrandPalette.current
        BoxWithConstraints(modifier = Modifier.fillMaxSize().background(brand.page)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = maxHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(all = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                content = content,
            )
        }
    }
}

@Composable
private fun StartupPrimaryButton(label: String, onClick: () -> Unit) {
    val brand = LocalBrandPalette.current
    TlButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(height = 52.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = brand.primary,
            contentColor = brand.onPrimary,
        ),
    ) {
        Text(text = label)
    }
}

@Composable
private fun StartupSecondaryButton(label: String, onClick: () -> Unit) {
    TlOutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(height = 52.dp),
    ) {
        Text(text = label)
    }
}
