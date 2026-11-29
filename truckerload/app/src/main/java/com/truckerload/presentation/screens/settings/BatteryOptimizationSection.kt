package com.truckerload.presentation.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.truckerload.R
import com.truckerload.presentation.theme.TruckColorPalette
import com.truckerload.utils.BatteryOptimizationHelper
import com.truckerload.presentation.components.TlButton as Button

@Composable
internal fun BatteryOptimizationContent(context: android.content.Context, tc: TruckColorPalette) {
    var ignoring by remember { mutableStateOf(BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)) }

    // The system battery screen is a different activity: the answer is only known once the user
    // is back, so read it on every resume (not right after opening the screen).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ignoring = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.settings_battery_desc),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
        )
        Spacer(Modifier.height(8.dp))
        if (!ignoring) {
            Button(
                onClick = {
                    BatteryOptimizationHelper.requestIgnoreBatteryOptimizations(context)
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text(stringResource(R.string.settings_battery_button))
            }
        } else {
            Text(
                text = stringResource(R.string.settings_battery_ok),
                style = MaterialTheme.typography.bodySmall,
                color = tc.AccentProfit,
            )
        }
    }
}
