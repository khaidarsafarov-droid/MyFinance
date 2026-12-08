@file:Suppress("ktlint")

package com.truckerload.presentation.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.week.WeekStartDay
import com.truckerload.presentation.theme.AppFilterChip
import com.truckerload.presentation.theme.BentoGlassSection
import com.truckerload.presentation.theme.LocalTruckColors
import java.text.DateFormatSymbols

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeekStartSettingsSection(loadsStart: WeekStartDay, dieselStart: WeekStartDay, modifier: Modifier = Modifier) {
    val prefs: SettingsPreferencesViewModel = hiltViewModel()
    val rebinding by prefs.weekRebindInProgress.collectAsStateWithLifecycle()
    val locale = LocalLocale.current.platformLocale
    val labels = remember(locale) {
        val names = DateFormatSymbols(locale).shortWeekdays
        WeekStartDay.entries.associateWith { day ->
            names.getOrNull(day.calendarDay).orEmpty().replace(".", "").ifBlank { day.name }
        }
    }
    var pendingChange by remember { mutableStateOf<Pair<Boolean, WeekStartDay>?>(null) }

    BentoGlassSection(
        title = stringResource(R.string.settings_week_start_title),
        subtitle = stringResource(R.string.settings_week_start_desc),
        modifier = modifier,
    ) {
        WeekStartChipRow(
            title = stringResource(R.string.settings_week_start_loads),
            selected = loadsStart,
            labels = labels,
            enabled = !rebinding,
            onSelect = { day ->
                if (rebinding || day == loadsStart) return@WeekStartChipRow
                pendingChange = true to day
            },
        )
        WeekStartChipRow(
            title = stringResource(R.string.settings_week_start_diesel),
            selected = dieselStart,
            labels = labels,
            enabled = !rebinding,
            onSelect = { day ->
                if (rebinding || day == dieselStart) return@WeekStartChipRow
                pendingChange = false to day
            },
        )
        if (rebinding) {
            WeekStartRebindProgress()
        }
    }

    pendingChange?.let { (forLoads, day) ->
        WeekStartConfirmDialog(
            enabled = !rebinding,
            onConfirm = {
                if (forLoads) prefs.setLoadsWeekStart(day) else prefs.setDieselWeekStart(day)
                pendingChange = null
            },
            onDismiss = { if (!rebinding) pendingChange = null },
        )
    }
}

@Composable
private fun WeekStartConfirmDialog(
    enabled: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_week_start_recalc_title)) },
        text = { Text(stringResource(R.string.settings_week_start_recalc_body)) },
        confirmButton = {
            TextButton(enabled = enabled, onClick = onConfirm) {
                Text(stringResource(R.string.settings_week_start_recalc_confirm))
            }
        },
        dismissButton = {
            TextButton(enabled = enabled, onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekStartChipRow(
    title: String,
    selected: WeekStartDay,
    labels: Map<WeekStartDay, String>,
    enabled: Boolean,
    onSelect: (WeekStartDay) -> Unit,
) {
    val tc = LocalTruckColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = tc.TextPrimary,
            modifier = Modifier.padding(top = 4.dp),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WeekStartDay.entries.forEach { day ->
                AppFilterChip(
                    selected = selected == day,
                    enabled = enabled,
                    onClick = { onSelect(day) },
                    label = {
                        Text(
                            labels[day].orEmpty(),
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun WeekStartRebindProgress() {
    val tc = LocalTruckColors.current
    Row(
        modifier = Modifier.padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(size = 18.dp),
            strokeWidth = 2.dp,
            color = tc.AccentPrimary,
        )
        Text(
            text = stringResource(R.string.settings_week_rebind_progress),
            style = MaterialTheme.typography.bodyMedium,
            color = tc.TextSecondary,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}
