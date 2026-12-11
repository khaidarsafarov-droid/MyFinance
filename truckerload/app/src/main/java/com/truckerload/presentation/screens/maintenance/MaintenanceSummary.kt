package com.truckerload.presentation.screens.maintenance

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.maintenance.MaintenanceDueRules
import com.truckerload.domain.maintenance.MaintenanceVisits
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceDueState
import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceVisitPhoto
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.BentoGlassTheme
import com.truckerload.presentation.theme.LocalTruckColors
import java.time.LocalDate

/** Top of the screen: next service due + spend this year. */
@Composable
internal fun MaintenanceSummaryRow(
    activeProgress: List<MaintenanceProgress>,
    archive: List<MaintenanceArchiveEntry>,
    photos: List<MaintenanceVisitPhoto>,
    onUpdateOdometer: () -> Unit,
) {
    val tc = LocalTruckColors.current
    val next = MaintenanceDueRules.mostUrgent(activeProgress)
    val year = LocalDate.now().year
    val spend = MaintenanceVisits.yearToDate(MaintenanceVisits.group(archive, photos), year)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BentoGlassCard(modifier = Modifier.weight(1f).dueBorder(next?.dueState)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.maintenance_summary_next),
                    style = MaterialTheme.typography.labelMedium,
                    color = tc.TextSecondary,
                )
                if (next == null) {
                    Text(stringResource(R.string.maintenance_summary_none), color = tc.TextPrimary)
                } else {
                    Text(next.task.title, color = tc.TextPrimary, style = MaterialTheme.typography.titleSmall)
                    Text(dueCaption(next), color = dueColor(next.dueState), style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(
                        progress = { next.progressFraction },
                        modifier = Modifier.fillMaxWidth(),
                        color = dueColor(next.dueState),
                    )
                }
            }
        }
        BentoGlassCard(modifier = Modifier.weight(1f)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.maintenance_summary_ytd),
                    style = MaterialTheme.typography.labelMedium,
                    color = tc.TextSecondary,
                )
                Text(
                    money(spend.total.cents),
                    color = tc.AccentExpense,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    pluralStringResource(
                        R.plurals.maintenance_summary_visits,
                        spend.visitCount,
                        spend.visitCount,
                        year,
                    ),
                    color = tc.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
                androidx.compose.material3.TextButton(onClick = onUpdateOdometer) {
                    Text(stringResource(R.string.maintenance_update_odometer), color = tc.AccentPrimary)
                }
            }
        }
    }
}

/** Gold border when due soon, red when overdue; nothing when on track. */
@Composable
internal fun Modifier.dueBorder(state: MaintenanceDueState?): Modifier {
    val tc = LocalTruckColors.current
    val color = when (state) {
        MaintenanceDueState.OVERDUE -> tc.AccentExpense
        MaintenanceDueState.DUE_SOON -> tc.AccentPrimary
        else -> return this
    }
    return this.border(1.5.dp, color.copy(alpha = 0.8f), RoundedCornerShape(BentoGlassTheme.CardRadius))
}

@Composable
internal fun dueColor(state: MaintenanceDueState) = when (state) {
    MaintenanceDueState.OVERDUE -> LocalTruckColors.current.AccentExpense
    MaintenanceDueState.DUE_SOON -> LocalTruckColors.current.AccentPrimary
    MaintenanceDueState.OK -> LocalTruckColors.current.TextPrimary
}

@Composable
internal fun dueCaption(progress: MaintenanceProgress): String {
    val milesLeft = progress.milesRemaining
    val milesOver = progress.milesOverdue
    val days = progress.daysRemaining
    return when (progress.dueState) {
        MaintenanceDueState.OVERDUE -> when {
            (milesOver ?: 0.0) > 0.0 -> stringResource(R.string.maintenance_overdue_by_mi, distanceText(milesOver!!))
            days != null && days < 0 -> overdueDays((-days).toInt())
            days == 0L -> stringResource(R.string.maintenance_due_today)
            else -> stringResource(R.string.maintenance_urgent_message)
        }

        MaintenanceDueState.DUE_SOON, MaintenanceDueState.OK -> {
            val parts = buildList {
                if (milesLeft != null) add(stringResource(R.string.maintenance_mi_left, distanceText(milesLeft)))
                when {
                    days == null -> Unit
                    days < 0 -> add(stringResource(R.string.maintenance_overdue_days, -days))
                    days == 0L -> add(stringResource(R.string.maintenance_due_today))
                    else -> add(stringResource(R.string.maintenance_days_left, days))
                }
            }
            parts.joinToString(" · ").ifBlank { stringResource(R.string.maintenance_ok_status) }
        }
    }
}

@Composable
private fun overdueDays(n: Int): String = pluralStringResource(R.plurals.maintenance_overdue_by_days, n, n)
