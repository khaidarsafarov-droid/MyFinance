package com.truckerload.presentation.screens.maintenance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.maintenance.MaintenanceCategory
import com.truckerload.domain.maintenance.MaintenanceVisit
import com.truckerload.domain.maintenance.MaintenanceVisits
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceVisitPhoto
import com.truckerload.domain.money.Money
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppFilterChip
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton

/** Filter chips over the history: All, Oil/PM, Tires, Inspections, Repairs. */
internal val HISTORY_FILTERS: List<MaintenanceCategory?> = listOf(
    null,
    MaintenanceCategory.OIL,
    MaintenanceCategory.TIRES,
    MaintenanceCategory.INSPECTION,
    MaintenanceCategory.REPAIR,
)

/** Service history: compact rows (date · odometer · total ›) that open the detail view. */
@Composable
fun MaintenanceArchiveSection(
    archive: List<MaintenanceArchiveEntry>,
    photos: List<MaintenanceVisitPhoto>,
    filter: MaintenanceCategory?,
    onFilter: (MaintenanceCategory?) -> Unit,
    onAddArchive: () -> Unit,
    onOpenVisit: (Long) -> Unit,
    onEditVisit: (List<Long>) -> Unit,
    onDeleteVisit: (List<Long>) -> Unit,
) {
    val tc = LocalTruckColors.current
    val visits = remember(archive, photos) { MaintenanceVisits.group(archive, photos) }
    val shown = remember(visits, filter) { MaintenanceVisits.filter(visits, filter) }

    SectionHeader(title = stringResource(R.string.maintenance_history_section), onAdd = onAddArchive)
    if (visits.isEmpty()) {
        BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.maintenance_empty_archive),
                    color = tc.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = onAddArchive, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.maintenance_add_service))
                }
            }
        }
    }
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HISTORY_FILTERS.forEach { category ->
            AppFilterChip(
                selected = filter == category,
                onClick = { onFilter(category) },
                label = { Text(filterLabel(category)) },
            )
        }
    }
    if (shown.isEmpty()) {
        EmptyHint(stringResource(R.string.maintenance_history_filter_empty))
    }
    shown.forEach { visit ->
        VisitRow(
            visit = visit,
            onOpen = { onOpenVisit(visit.createdAt) },
            onEdit = { onEditVisit(visit.ids) },
            onDelete = { onDeleteVisit(visit.ids) },
        )
    }
}

@Composable
internal fun filterLabel(category: MaintenanceCategory?): String = stringResource(
    when (category) {
        null -> R.string.maintenance_filter_all
        MaintenanceCategory.OIL -> R.string.maintenance_category_oil
        MaintenanceCategory.TIRES -> R.string.maintenance_category_tires
        MaintenanceCategory.INSPECTION -> R.string.maintenance_filter_inspections
        MaintenanceCategory.REPAIR -> R.string.maintenance_filter_repairs
        MaintenanceCategory.OTHER -> R.string.maintenance_category_other
    },
)

internal fun visitTitle(visit: MaintenanceVisit): String =
    visit.shopName.ifBlank { visit.lines.firstOrNull()?.description.orEmpty() }

@Composable
private fun VisitRow(visit: MaintenanceVisit, onOpen: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val tc = LocalTruckColors.current
    val total = visit.lines.map { it.amount }.fold(Money.ZERO, Money::plus)
    val meta = listOfNotNull(
        visit.serviceDate,
        visit.odometer?.let { distanceText(it) },
        formatArchiveLineAmount(total),
    ).joinToString(" · ")
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(visitTitle(visit), color = tc.TextPrimary, style = MaterialTheme.typography.titleSmall)
                Text(meta, style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary)
                val tags = listOfNotNull(
                    categoryLabel(visit.category).takeIf { visit.category != MaintenanceCategory.OTHER },
                    stringResource(
                        R.string.maintenance_photos_count,
                        visit.photos.size,
                    ).takeIf { visit.photos.isNotEmpty() },
                )
                if (tags.isNotEmpty()) {
                    Text(
                        tags.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = tc.AccentPrimary,
                    )
                }
            }
            ReminderMenu(onEdit = onEdit, onSnooze = null, onDelete = onDelete)
            Icon(AppIcons.ChevronRight, contentDescription = null, tint = tc.TextSecondary)
        }
    }
}

/** Dollar text for a service line, from integer cents, with two decimals. */
internal fun formatArchiveLineAmount(amount: Money): String = MoneyFormat.formatCurrency(amount, decimals = 2)
