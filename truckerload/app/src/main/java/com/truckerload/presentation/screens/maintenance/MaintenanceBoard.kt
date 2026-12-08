package com.truckerload.presentation.screens.maintenance

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.maintenance.MaintenanceCostSummaries
import com.truckerload.domain.maintenance.MaintenanceHistoryFilter
import com.truckerload.domain.maintenance.MaintenanceVisit
import com.truckerload.domain.maintenance.MaintenanceVisits
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceTask
import com.truckerload.presentation.components.TlOutlinedButton
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import kotlinx.coroutines.flow.SharedFlow
import java.time.LocalDate
import java.util.Locale

private const val TAB_REMINDERS = 0
private const val TAB_HISTORY = 1
private const val COMPLETED_LIMIT = 10
private const val YEAR_PREFIX = 4

@Suppress("LongMethod")
@Composable
internal fun MaintenanceBoard(
    padding: androidx.compose.foundation.layout.PaddingValues,
    taskSaved: SharedFlow<Unit>,
    activeProgress: List<MaintenanceProgress>,
    completedTasks: List<MaintenanceTask>,
    archive: List<MaintenanceArchiveEntry>,
    yearMiles: Double,
    truckMiles: Double?,
    truckCalibratedAt: Long?,
    isProcessingPhoto: Boolean,
    onAddTask: () -> Unit,
    onCompleteTask: (Long) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onEditTask: (Long) -> Unit,
    onAddArchive: () -> Unit,
    onDeleteVisit: (List<Long>) -> Unit,
    onOpenPhoto: (String) -> Unit,
    onEditVisit: (List<Long>) -> Unit,
    onCalibrate: (String) -> Unit,
    onExport: (List<MaintenanceVisit>) -> Unit = {},
) {
    var tab by rememberSaveable { mutableIntStateOf(TAB_REMINDERS) }
    var query by rememberSaveable { mutableStateOf("") }
    var yearText by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    val summary = MaintenanceCostSummaries.from(archive, LocalDate.now(), yearMiles)
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { MaintenanceReminderHost(taskSaved = taskSaved) }
        item {
            TruckOdometerBar(
                miles = truckMiles,
                calibratedAt = truckCalibratedAt,
                onSave = onCalibrate,
            )
        }
        item {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(
                    selected = tab == TAB_REMINDERS,
                    onClick = { tab = TAB_REMINDERS },
                    text = { Text(stringResource(R.string.maintenance_tab_reminders)) },
                )
                Tab(
                    selected = tab == TAB_HISTORY,
                    onClick = { tab = TAB_HISTORY },
                    text = { Text(stringResource(R.string.maintenance_tab_history)) },
                )
            }
        }
        if (tab == TAB_REMINDERS) {
            item { SectionHeader(stringResource(R.string.maintenance_active_section), onAddTask) }
            if (activeProgress.isEmpty()) {
                item {
                    EmptyHint(
                        text = stringResource(R.string.maintenance_empty_tasks),
                        actionLabel = stringResource(R.string.maintenance_empty_add),
                        onAction = onAddTask,
                    )
                }
            }
            items(activeProgress, key = { it.task.id }) { progress ->
                ActiveTaskCard(
                    progress = progress,
                    onComplete = { onCompleteTask(progress.task.id) },
                    onDelete = { onDeleteTask(progress.task.id) },
                    onEdit = { onEditTask(progress.task.id) },
                )
            }
            if (completedTasks.isNotEmpty()) {
                item {
                    Text(
                        stringResource(R.string.maintenance_completed_section),
                        style = MaterialTheme.typography.titleMedium,
                        color = LocalTruckColors.current.TextSecondary,
                    )
                }
                items(completedTasks.take(COMPLETED_LIMIT), key = { "done-${it.id}" }) { task ->
                    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
                    CompletedTaskRow(
                        task = task,
                        locale = locale,
                        onEditTask = onEditTask,
                        onDeleteTask = onDeleteTask,
                    )
                }
            }
        } else {
            item { MaintenanceSpendCard(summary) }
            item {
                HistoryFilters(
                    query = query,
                    yearText = yearText,
                    category = category,
                    years = archive.map { it.serviceDate.take(YEAR_PREFIX) }
                        .filter { it.length == YEAR_PREFIX }
                        .distinct(),
                    onQuery = { query = it },
                    onYear = { yearText = it },
                    onCategory = { category = it },
                    onExport = {
                        val shown = MaintenanceVisits.group(
                            MaintenanceHistoryFilter.apply(
                                archive,
                                yearText.toIntOrNull(),
                                category,
                                query,
                            ),
                        )
                        onExport(shown)
                    },
                )
            }
            item { SectionHeader(stringResource(R.string.maintenance_archive_section), onAddArchive) }
            if (isProcessingPhoto) {
                item {
                    Text(
                        stringResource(R.string.maintenance_ocr_processing),
                        color = LocalTruckColors.current.TextSecondary,
                    )
                }
            }
            val visits = com.truckerload.domain.maintenance.MaintenanceVisits.group(
                MaintenanceHistoryFilter.apply(archive, yearText.toIntOrNull(), category, query),
            )
            if (visits.isEmpty()) {
                item {
                    EmptyHint(
                        text = stringResource(R.string.maintenance_empty_archive),
                        actionLabel = stringResource(R.string.maintenance_empty_add_visit),
                        onAction = onAddArchive,
                    )
                }
            }
            items(visits, key = { "${it.serviceDate}-${it.createdAt}-${it.photoPath}" }) { visit ->
                VisitCard(
                    visit = visit,
                    onDelete = { onDeleteVisit(visit.ids) },
                    onOpenPhoto = onOpenPhoto,
                    onEdit = { onEditVisit(visit.ids) },
                )
            }
        }
        item { androidx.compose.foundation.layout.Spacer(Modifier.padding(bottom = 12.dp)) }
    }
}

@Composable
private fun MaintenanceSpendCard(summary: com.truckerload.domain.maintenance.MaintenanceCostSummary) {
    val tc = LocalTruckColors.current
    val year = String.format(Locale.US, "%,.2f", MaintenanceCostSummaries.dollars(summary.yearCents))
    val month = String.format(Locale.US, "%,.2f", MaintenanceCostSummaries.dollars(summary.monthCents))
    val perMile = String.format(Locale.US, "%,.3f", summary.dollarsPerMile)
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.maintenance_spend_year, year),
                color = tc.TextPrimary,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                stringResource(R.string.maintenance_spend_month, month),
                color = tc.TextSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                stringResource(R.string.maintenance_spend_per_mile, perMile),
                color = tc.AccentPrimary,
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }
}

@Suppress("LongMethod")
@Composable
private fun TruckOdometerBar(
    miles: Double?,
    calibratedAt: Long?,
    onSave: (String) -> Unit,
) {
    val tc = LocalTruckColors.current
    var editing by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var text by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableStateOf(miles?.let { formatStoredMiles(it, false) }.orEmpty())
    }
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.maintenance_truck_odometer), color = tc.TextPrimary)
                val reading = miles?.let { formatStoredMiles(it, com.truckerload.domain.units.DisplayUnits.isMetric) }
                    ?: stringResource(R.string.maintenance_odometer_unset)
                val whenSet = formatMaintenanceInstant(calibratedAt, locale)
                val label = if (whenSet.isBlank()) {
                    reading
                } else {
                    stringResource(R.string.maintenance_odometer_set, reading, whenSet)
                }
                Text(
                    text = label,
                    color = tc.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            TlOutlinedButton(onClick = { editing = true }) {
                Text(stringResource(R.string.maintenance_calibrate))
            }
        }
    }
    if (editing) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { editing = false },
            containerColor = tc.CardBackground,
            title = { Text(stringResource(R.string.maintenance_calibrate), color = tc.TextPrimary) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text(stringResource(R.string.maintenance_current_odometer)) },
                    singleLine = true,
                    colors = com.truckerload.presentation.theme.AppTextFieldDefaults.outlined(
                        androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                    ),
                )
            },
            confirmButton = {
                com.truckerload.presentation.components.TlTextButton(onClick = {
                    onSave(text)
                    editing = false
                }) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = {
                com.truckerload.presentation.components.TlTextButton(onClick = { editing = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun HistoryFilters(
    query: String,
    yearText: String,
    category: String,
    years: List<String>,
    onQuery: (String) -> Unit,
    onYear: (String) -> Unit,
    onCategory: (String) -> Unit,
    onExport: () -> Unit,
) {
    val tc = LocalTruckColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.material3.OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            label = { Text(stringResource(R.string.maintenance_search)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = com.truckerload.presentation.theme.AppTextFieldDefaults.outlined(tc.TextPrimary),
        )
        Row(
            modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            com.truckerload.presentation.theme.AppFilterChip(
                selected = yearText.isEmpty(),
                onClick = { onYear("") },
                label = { Text(stringResource(R.string.maintenance_filter_all)) },
            )
            years.forEach { year ->
                com.truckerload.presentation.theme.AppFilterChip(
                    selected = yearText == year,
                    onClick = { onYear(year) },
                    label = { Text(year) },
                )
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            com.truckerload.presentation.theme.AppFilterChip(
                selected = category.isEmpty(),
                onClick = { onCategory("") },
                label = { Text(stringResource(R.string.maintenance_filter_all)) },
            )
            MaintenancePreset.entries.forEach { preset ->
                com.truckerload.presentation.theme.AppFilterChip(
                    selected = category == preset.category,
                    onClick = { onCategory(preset.category) },
                    label = { Text(stringResource(preset.titleRes)) },
                )
            }
        }
        TlOutlinedButton(onClick = onExport, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.maintenance_export_pdf))
        }
    }
}
