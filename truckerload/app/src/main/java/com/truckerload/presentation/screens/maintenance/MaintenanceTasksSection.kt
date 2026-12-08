@file:Suppress("ktlint")

package com.truckerload.presentation.screens.maintenance

import com.truckerload.presentation.icons.AppIcons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import java.util.Locale

@Composable
fun MaintenanceTasksSection(
    activeProgress: List<MaintenanceProgress>,
    completedTasks: List<MaintenanceTask>,
    onAddTask: () -> Unit,
    onCompleteTask: (Long) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onEditTask: (Long) -> Unit = {},
) {
    val tc = LocalTruckColors.current
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]

    SectionHeader(
        title = stringResource(R.string.maintenance_active_section),
        onAdd = onAddTask,
    )
    if (activeProgress.isEmpty()) {
        EmptyHint(
            text = stringResource(R.string.maintenance_empty_tasks),
            actionLabel = stringResource(R.string.maintenance_empty_add),
            onAction = onAddTask,
        )
    } else {
        activeProgress.forEach { progress ->
            ActiveTaskCard(
                progress = progress,
                onComplete = { onCompleteTask(progress.task.id) },
                onDelete = { onDeleteTask(progress.task.id) },
                onEdit = { onEditTask(progress.task.id) },
            )
        }
    }

    if (completedTasks.isNotEmpty()) {
        Text(
            text = stringResource(R.string.maintenance_completed_section),
            style = MaterialTheme.typography.titleMedium,
            color = tc.TextSecondary,
            modifier = Modifier.padding(top = 8.dp),
        )
        completedTasks.take(10).forEach { task ->
            CompletedTaskRow(task, locale, onEditTask, onDeleteTask)
        }
    }
}

@Composable
internal fun CompletedTaskRow(
    task: MaintenanceTask,
    locale: java.util.Locale,
    onEditTask: (Long) -> Unit,
    onDeleteTask: (Long) -> Unit,
) {
    val tc = LocalTruckColors.current
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.CheckCircle, contentDescription = null, tint = tc.AccentPrimary)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                val completedLabel = formatMaintenanceInstant(task.completedAt, locale)
                    .ifBlank { formatMaintenanceDate(task.startDate, locale) }
                Text(task.title, color = tc.TextPrimary)
                Text(completedLabel, style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary)
            }
            IconButton(onClick = { onEditTask(task.id) }) {
                Icon(
                    AppIcons.Edit,
                    contentDescription = stringResource(R.string.maintenance_edit),
                    tint = tc.TextSecondary,
                )
            }
            IconButton(onClick = { onDeleteTask(task.id) }) {
                Icon(AppIcons.Delete, contentDescription = stringResource(R.string.common_delete), tint = tc.TextSecondary)
            }
        }
    }
}

@Composable
internal fun SectionHeader(
    title: String,
    onAdd: () -> Unit,
    addIcon: androidx.compose.ui.graphics.vector.ImageVector = AppIcons.Add,
) {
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
internal fun EmptyHint(
    text: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val tc = LocalTruckColors.current
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = text, color = tc.TextSecondary, style = MaterialTheme.typography.bodyMedium)
            if (actionLabel != null && onAction != null) {
                com.truckerload.presentation.components.TlButton(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
internal fun ActiveTaskCard(
    progress: MaintenanceProgress,
    onComplete: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
) {
    val tc = LocalTruckColors.current
    val task = progress.task
    val urgent = progress.isDue
    val soon = progress.isDueSoon && !urgent
    val statusLabel = stringResource(
        when {
            urgent -> R.string.maintenance_urgent_badge
            soon -> R.string.maintenance_soon_badge
            else -> R.string.maintenance_ok_status
        },
    )
    val accent = when {
        urgent -> tc.AccentExpense
        soon -> tc.AccentWarning
        else -> tc.AccentPrimary
    }
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val dueLabel = when (task.reminderType) {
        MaintenanceReminderType.MILES -> {
            val remaining = progress.milesRemaining ?: 0.0
            String.format(Locale.US, "%,.0f", remaining)
        }
        MaintenanceReminderType.DATE -> dateRemainingLabel(progress, task)
        MaintenanceReminderType.MILES_OR_DATE -> {
            val miles = progress.milesRemaining?.let { String.format(Locale.US, "%,.0f", it) }
            val date = dateRemainingLabel(progress, task)
            listOfNotNull(miles, date.takeIf { it.isNotBlank() }).joinToString(" · ")
        }
    }
    val taskDescription = stringResource(
        R.string.maintenance_task_content_description,
        task.title,
        dueLabel,
        statusLabel,
    )
    BentoGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = taskDescription },
        borderColor = when {
            urgent -> tc.AccentExpense.copy(alpha = 0.55f)
            soon -> tc.AccentWarning.copy(alpha = 0.7f)
            else -> null
        },
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AppIcons.Build,
                    contentDescription = null,
                    tint = accent,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = tc.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (urgent || soon) {
                    Text(
                        text = statusLabel,
                        color = accent,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            Text(
                text = stringResource(
                    R.string.maintenance_service_date,
                    formatMaintenanceDate(task.startDate, locale),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
            )
            val showsDate = task.reminderType != MaintenanceReminderType.MILES && !task.dueDate.isNullOrBlank()
            if (showsDate) {
                Text(
                    text = stringResource(
                        R.string.maintenance_due_target,
                        formatMaintenanceDate(task.dueDate, locale),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (urgent || soon) accent else tc.TextSecondary,
                )
            }
            when (task.reminderType) {
                MaintenanceReminderType.MILES -> {
                    val metric = com.truckerload.domain.units.DisplayUnits.isMetric
                    fun shown(miles: Double) = String.format(
                        Locale.US,
                        "%,.0f",
                        com.truckerload.domain.units.MeasurementUnits.displayDistance(miles),
                    )
                    val driven = shown(progress.milesDrivenSinceStart)
                    val remaining = shown(progress.milesRemaining ?: 0.0)
                    val estimated = shown(progress.estimatedOdometer ?: 0.0)
                    val target = shown(progress.targetOdometer ?: 0.0)
                    Text(
                        stringResource(
                            if (metric) R.string.maintenance_km_progress else R.string.maintenance_miles_progress,
                            driven,
                            remaining,
                            progress.loadsCounted,
                        ),
                        color = if (urgent || soon) accent else tc.TextPrimary,
                    )
                    if (urgent) {
                        Text(
                            stringResource(R.string.maintenance_urgent_message),
                            color = tc.AccentExpense,
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    Text(
                        stringResource(
                            if (metric) {
                                R.string.maintenance_odometer_estimate_km
                            } else {
                                R.string.maintenance_odometer_estimate
                            },
                            estimated,
                            target,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = tc.TextSecondary,
                    )
                    LinearProgressIndicator(
                        progress = { progress.progressFraction },
                        modifier = Modifier.fillMaxWidth(),
                        color = accent,
                    )
                }
                MaintenanceReminderType.DATE -> {
                    Text(
                        text = dateRemainingLabel(progress, task),
                        color = if (urgent || soon) accent else tc.TextPrimary,
                    )
                    if (urgent) {
                        Text(
                            stringResource(R.string.maintenance_urgent_message),
                            color = tc.AccentExpense,
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
                MaintenanceReminderType.MILES_OR_DATE -> {
                    if ((task.intervalMiles ?: 0.0) > 0.0) {
                        val remaining = String.format(Locale.US, "%,.0f", progress.milesRemaining ?: 0.0)
                        val driven = String.format(Locale.US, "%,.0f", progress.milesDrivenSinceStart)
                        Text(
                            stringResource(
                                R.string.maintenance_miles_progress,
                                driven,
                                remaining,
                                progress.loadsCounted,
                            ),
                            color = if (urgent || soon) accent else tc.TextPrimary,
                        )
                    }
                    if (!task.dueDate.isNullOrBlank()) {
                        Text(
                            text = dateRemainingLabel(progress, task),
                            color = if (urgent || soon) accent else tc.TextPrimary,
                        )
                    }
                    if (urgent) {
                        Text(
                            stringResource(R.string.maintenance_urgent_message),
                            color = tc.AccentExpense,
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onComplete, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.maintenance_mark_done))
                }
                IconButton(onClick = onEdit) {
                    Icon(
                        AppIcons.Edit,
                        contentDescription = stringResource(R.string.maintenance_edit),
                        tint = tc.TextSecondary,
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(AppIcons.Delete, contentDescription = stringResource(R.string.common_delete), tint = tc.TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun dateRemainingLabel(progress: MaintenanceProgress, task: MaintenanceTask): String {
    val days = progress.daysRemaining
    return when {
        days == null -> task.dueDate.orEmpty()
        days < 0 -> stringResource(R.string.maintenance_overdue_days, -days)
        days == 0L -> stringResource(R.string.maintenance_due_today)
        else -> stringResource(R.string.maintenance_days_left, days)
    }
}
