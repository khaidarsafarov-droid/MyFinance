package com.truckerload.presentation.screens.maintenance

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.maintenance.MaintenanceDueRules
import com.truckerload.domain.model.MaintenanceDueState
import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.motion.OriginAnchoredMenu
import com.truckerload.presentation.motion.staggeredEntrance
import com.truckerload.presentation.theme.AppFilterChip
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton

/** Active reminders, most urgent first. Completed reminders are kept but not listed (history replaces them). */
@Composable
fun MaintenanceTasksSection(
    activeProgress: List<MaintenanceProgress>,
    onAddTask: () -> Unit,
    onQuickAdd: (QuickReminder) -> Unit,
    onCompleteTask: (Long) -> Unit,
    onEditTask: (Long) -> Unit,
    onSnoozeTask: (Long) -> Unit,
    onDeleteTask: (Long) -> Unit,
) {
    SectionHeader(title = stringResource(R.string.maintenance_active_section), onAdd = onAddTask)
    if (activeProgress.isEmpty()) {
        EmptyReminders(onAddTask = onAddTask, onQuickAdd = onQuickAdd)
        return
    }
    activeProgress.sortedWith(MaintenanceDueRules.urgencyOrder).forEachIndexed { index, progress ->
        val id = progress.task.id
        Box(Modifier.staggeredEntrance(index, id)) {
            ActiveTaskCard(
                progress = progress,
                onComplete = { onCompleteTask(id) },
                onEdit = { onEditTask(id) },
                onSnooze = { onSnoozeTask(id) },
                onDelete = { onDeleteTask(id) },
            )
        }
    }
}

@Composable
internal fun SectionHeader(title: String, onAdd: () -> Unit, addIcon: ImageVector = AppIcons.Add) {
    val tc = LocalTruckColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = tc.TextPrimary)
        IconButton(
            onClick = onAdd,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape),
        ) {
            Icon(addIcon, contentDescription = title, tint = tc.AccentPrimary, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
internal fun EmptyHint(text: String) {
    val tc = LocalTruckColors.current
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = text,
            modifier = Modifier.padding(16.dp),
            color = tc.TextSecondary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun EmptyReminders(onAddTask: () -> Unit, onQuickAdd: (QuickReminder) -> Unit) {
    val tc = LocalTruckColors.current
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                stringResource(R.string.maintenance_empty_tasks),
                color = tc.TextSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickReminder.entries.forEach { quick ->
                    AppFilterChip(
                        selected = false,
                        onClick = { onQuickAdd(quick) },
                        label = { Text(quickLabel(quick)) },
                    )
                }
            }
            OutlinedButton(onClick = onAddTask, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.maintenance_add_reminder))
            }
        }
    }
}

@Composable
internal fun quickLabel(quick: QuickReminder): String {
    val parts = listOfNotNull(
        quickTitle(quick),
        quick.miles?.let { distanceText(it) },
        quick.days?.let { pluralStringResource(R.plurals.maintenance_n_days, it, it) },
    )
    return parts.joinToString(" · ")
}

@Composable
internal fun quickTitle(quick: QuickReminder): String = when (quick) {
    QuickReminder.OIL -> stringResource(R.string.maintenance_quick_oil)
    QuickReminder.DOT -> stringResource(R.string.maintenance_quick_dot)
    QuickReminder.TIRES -> stringResource(R.string.maintenance_quick_tires)
}

@Suppress("LongMethod")
@Composable
private fun ActiveTaskCard(
    progress: MaintenanceProgress,
    onComplete: () -> Unit,
    onEdit: () -> Unit,
    onSnooze: () -> Unit,
    onDelete: () -> Unit,
) {
    val tc = LocalTruckColors.current
    val task = progress.task
    val state = progress.dueState
    val accent = dueColor(state)
    val caption = dueCaption(progress)
    val statusLabel = stringResource(
        when (state) {
            MaintenanceDueState.OVERDUE -> R.string.maintenance_overdue_badge
            MaintenanceDueState.DUE_SOON -> R.string.maintenance_due_soon_badge
            MaintenanceDueState.OK -> R.string.maintenance_ok_status
        },
    )
    val description = stringResource(R.string.maintenance_task_content_description, task.title, caption, statusLabel)
    BentoGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .dueBorder(state)
            .semantics { contentDescription = description },
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AppIcons.Build,
                    contentDescription = null,
                    tint = if (state == MaintenanceDueState.OK) tc.AccentPrimary else accent,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = tc.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (state != MaintenanceDueState.OK) {
                    Text(text = statusLabel, color = accent, style = MaterialTheme.typography.labelLarge)
                }
            }
            Text(caption, color = accent, style = MaterialTheme.typography.bodyLarge)
            TaskDetails(progress)
            LinearProgressIndicator(
                progress = { progress.progressFraction },
                modifier = Modifier.fillMaxWidth(),
                color = if (state == MaintenanceDueState.OK) tc.AccentPrimary else accent,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state == MaintenanceDueState.OVERDUE) {
                    Button(onClick = onComplete, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.maintenance_mark_done))
                    }
                } else {
                    OutlinedButton(onClick = onComplete, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.maintenance_mark_done))
                    }
                }
                ReminderMenu(onEdit = onEdit, onSnooze = onSnooze, onDelete = onDelete)
            }
        }
    }
}

@Composable
private fun TaskDetails(progress: MaintenanceProgress) {
    val tc = LocalTruckColors.current
    val task = progress.task
    val lines = buildList {
        add(stringResource(R.string.maintenance_service_date, task.startDate))
        val target = progress.targetOdometer
        if (task.hasMileTarget && target != null) {
            add(
                stringResource(
                    R.string.maintenance_odometer_line,
                    distanceText(progress.estimatedOdometer ?: 0.0),
                    distanceText(target),
                ),
            )
            add(stringResource(R.string.maintenance_driven_since, distanceText(progress.milesDrivenSinceStart)))
        }
        progress.targetDate?.let { add(stringResource(R.string.maintenance_target_date, it)) }
    }
    lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary) }
}

/** "⋯" overflow: Edit, Snooze (+7 days / +500 mi), Delete (asks first). */
@Composable
internal fun ReminderMenu(onEdit: () -> Unit, onSnooze: (() -> Unit)?, onDelete: () -> Unit) {
    val tc = LocalTruckColors.current
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(48.dp)) {
            Icon(
                AppIcons.MoreHoriz,
                contentDescription = stringResource(R.string.maintenance_more_actions),
                tint = tc.TextSecondary,
            )
        }
        OriginAnchoredMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.common_edit)) },
                leadingIcon = { Icon(AppIcons.Edit, contentDescription = null) },
                onClick = {
                    open = false
                    onEdit()
                },
            )
            if (onSnooze != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.maintenance_snooze_action)) },
                    leadingIcon = { Icon(AppIcons.CalendarMonth, contentDescription = null) },
                    onClick = {
                        open = false
                        onSnooze()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.common_delete), color = tc.AccentExpense) },
                leadingIcon = { Icon(AppIcons.Delete, contentDescription = null, tint = tc.AccentExpense) },
                onClick = {
                    open = false
                    onDelete()
                },
            )
        }
    }
}
