@file:Suppress("ktlint")

package com.truckerload.presentation.screens.maintenance

import com.truckerload.presentation.icons.AppIcons

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.truckerload.R
import com.truckerload.domain.maintenance.MaintenanceVisit
import com.truckerload.domain.maintenance.MaintenanceVisits
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceVisitPhoto
import com.truckerload.domain.money.Money
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalSemantics
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat
import java.io.File
import java.util.Locale

@Composable
fun MaintenanceArchiveSection(
    archive: List<MaintenanceArchiveEntry>,
    photos: List<MaintenanceVisitPhoto>,
    onAddArchive: () -> Unit,
    onEditVisit: (List<Long>) -> Unit,
    onDeleteVisit: (List<Long>) -> Unit,
    onAddPhoto: (Long) -> Unit,
    onOpenPhoto: (Long, String) -> Unit,
) {
    val tc = LocalTruckColors.current
    val visits = remember(archive, photos) { MaintenanceVisits.group(archive, photos) }

    SectionHeader(
        title = stringResource(R.string.maintenance_archive_section),
        onAdd = onAddArchive,
    )
    Text(
        text = stringResource(R.string.maintenance_archive_hint),
        style = MaterialTheme.typography.bodySmall,
        color = tc.TextSecondary,
    )
    if (visits.isEmpty()) {
        EmptyHint(stringResource(R.string.maintenance_empty_archive))
    } else {
        visits.forEach { visit ->
            VisitCard(
                visit = visit,
                onEdit = { onEditVisit(visit.ids) },
                onDelete = { onDeleteVisit(visit.ids) },
                onAddPhoto = { onAddPhoto(visit.createdAt) },
                onOpenPhoto = { path -> onOpenPhoto(visit.createdAt, path) },
            )
        }
    }
}

@Composable
private fun VisitCard(
    visit: MaintenanceVisit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAddPhoto: () -> Unit,
    onOpenPhoto: (String) -> Unit,
) {
    val tc = LocalTruckColors.current
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val title = visit.shopName.ifBlank {
                        visit.lines.firstOrNull()?.description.orEmpty()
                    }
                    if (title.isNotBlank()) {
                        Text(
                            title,
                            color = tc.TextPrimary,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    if (visit.photos.isNotEmpty()) {
                        ReceiptAttachedBadge()
                    }
                }
                Text(visit.serviceDate, style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary)
                VisitLines(visit)
                Text(
                    stringResource(
                        R.string.maintenance_lines_total,
                        String.format(Locale.US, "%,.2f", visit.total),
                    ),
                    color = tc.AccentExpense,
                    style = MaterialTheme.typography.titleMedium,
                )
                VisitPhotoStrip(photos = visit.photos, onAddPhoto = onAddPhoto, onOpenPhoto = onOpenPhoto)
            }
            Column {
                IconButton(onClick = onEdit) {
                    Icon(
                        AppIcons.Edit,
                        contentDescription = stringResource(R.string.common_edit),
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

/** Item rows of a visit, shown when there is more than one item or a shop name. */
@Composable
private fun VisitLines(visit: MaintenanceVisit) {
    val tc = LocalTruckColors.current
    val showLineBreakdown = visit.lines.size > 1 || visit.shopName.isNotBlank()
    if (!showLineBreakdown) return
    visit.lines.forEach { line ->
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = line.description.ifBlank { stringResource(R.string.maintenance_line_name) },
                color = tc.TextSecondary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatArchiveLineAmount(line.amount),
                color = tc.TextSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Thumbnails of every photo on the visit plus a button to add more. */
@Composable
private fun VisitPhotoStrip(
    photos: List<MaintenanceVisitPhoto>,
    onAddPhoto: () -> Unit,
    onOpenPhoto: (String) -> Unit,
) {
    val tc = LocalTruckColors.current
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(photos, key = { _, photo -> photo.path }) { index, photo ->
            AsyncImage(
                model = File(photo.path),
                contentDescription = stringResource(R.string.maintenance_photo_thumb, index + 1),
                modifier = Modifier
                    .size(64.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { onOpenPhoto(photo.path) },
                contentScale = ContentScale.Crop,
            )
        }
        item(key = "add") {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .border(1.dp, tc.AccentPrimary, MaterialTheme.shapes.medium)
                    .clickable(onClick = onAddPhoto),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.CameraAlt,
                    contentDescription = stringResource(R.string.maintenance_add_photos),
                    tint = tc.AccentPrimary,
                )
            }
        }
    }
}

/** Dollar text for a service line, from integer cents, with two decimals. */
internal fun formatArchiveLineAmount(amount: Money): String =
    MoneyFormat.formatCurrency(amount, decimals = 2)

@Composable
private fun ReceiptAttachedBadge() {
    val tc = LocalTruckColors.current
    Row(
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(tc.Success),
        )
        Text(
            text = stringResource(R.string.maintenance_has_receipt),
            color = tc.Success,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
