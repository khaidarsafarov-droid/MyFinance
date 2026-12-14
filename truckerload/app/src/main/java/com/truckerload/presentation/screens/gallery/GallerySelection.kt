package com.truckerload.presentation.screens.gallery

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.utils.adaptiveGalleryMinCellSize
import com.truckerload.presentation.components.TlTextButton as TextButton

private const val SELECTED_SCALE = 0.94f

/**
 * Thumbnails of one load. Selected thumbs get a 3dp gold border, a slight inset and a solid
 * gold check badge with a navy tick, readable on white paperwork and on dark night photos.
 */
@Composable
internal fun GalleryGrid(
    kind: GalleryKind,
    items: List<GalleryMediaRef>,
    selecting: Boolean,
    selectedIds: Set<String>,
    onToggle: (String) -> Unit,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandPalette.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(adaptiveGalleryMinCellSize()),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items, key = { it.id }, contentType = { "gallery-item" }) { item ->
            val selected = item.id in selectedIds
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .semantics { if (selecting) this.selected = selected }
                    .combinedClickable(
                        onClick = { if (selecting) onToggle(item.id) else onOpen(item.id) },
                        onLongClick = { onToggle(item.id) },
                    ),
            ) {
                val thumbModifier = if (selected) {
                    Modifier
                        .fillMaxSize()
                        .scale(SELECTED_SCALE)
                        .border(3.dp, brand.primary, RoundedCornerShape(8.dp))
                } else {
                    Modifier.fillMaxSize()
                }
                GalleryThumb(
                    path = item.filePath,
                    kind = kind,
                    maxEdgePx = 384,
                    contentDescription = item.fileName,
                    modifier = thumbModifier,
                )
                if (selecting) {
                    SelectionBadge(
                        selected = selected,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionBadge(selected: Boolean, modifier: Modifier = Modifier) {
    val brand = LocalBrandPalette.current
    Box(
        modifier = modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(if (selected) brand.primary else brand.page.copy(alpha = 0.55f))
            .border(2.dp, if (selected) brand.onPrimary else brand.textPrimary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                AppIcons.Check,
                contentDescription = null,
                tint = brand.onPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** Bottom bar in select mode, within thumb reach: Share, Move to load, Delete. */
@Composable
internal fun GallerySelectionBar(
    enabled: Boolean,
    onShare: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = brand.card,
        border = BorderStroke(1.dp, brand.cardBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onShare, enabled = enabled) { Text(stringResource(R.string.share)) }
            TextButton(onClick = onMove, enabled = enabled) { Text(stringResource(R.string.gallery_move_to_load)) }
            TextButton(onClick = onDelete, enabled = enabled) { Text(stringResource(R.string.common_delete)) }
        }
    }
}

/** Newest / Oldest order inside a load. */
@Composable
internal fun GallerySortPill(newestFirst: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val brand = LocalBrandPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        Surface(
            modifier = Modifier
                .heightIn(min = 40.dp)
                .toggleable(value = newestFirst, role = Role.Switch, onValueChange = { onToggle() }),
            shape = RoundedCornerShape(percent = 50),
            color = brand.card,
            border = BorderStroke(1.dp, brand.cardBorder),
        ) {
            Text(
                text = stringResource(if (newestFirst) R.string.gallery_sort_newest else R.string.gallery_sort_oldest),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = brand.textPrimary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}
