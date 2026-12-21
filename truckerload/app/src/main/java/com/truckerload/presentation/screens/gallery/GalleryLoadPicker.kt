package com.truckerload.presentation.screens.gallery

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.motion.DepthModalBottomSheet
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalTruckColors

/**
 * Searchable load list in a bottom sheet. Used by the Gallery "By load" filter (loads that
 * hold files) and by "Move to load" (every load, plus an "Unlinked" row when [onUnlink] is set).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod", "LongParameterList")
internal fun GalleryLoadPickerSheet(
    title: String,
    kind: GalleryKind,
    items: List<GalleryMediaRef>,
    loads: List<GalleryLoadInfo>,
    onlyWithMedia: Boolean,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    onUnlink: (() -> Unit)? = null,
    excludeKey: String? = null,
) {
    val tc = LocalTruckColors.current
    val locale = LocalConfiguration.current.locales[0]
    var query by rememberSaveable { mutableStateOf("") }
    val picks = remember(items, loads, query, onlyWithMedia, locale, excludeKey) {
        GalleryCatalog.loadPicks(items, loads, query, onlyWithMedia, locale, excludeKey)
    }
    DepthModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LocalBrandPalette.current.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = tc.TextPrimary,
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.gallery_search_hint)) },
                leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                colors = AppTextFieldDefaults.outlined(),
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp),
            ) {
                if (onUnlink != null && query.isBlank()) {
                    item(key = "unlink") {
                        PickerRow(
                            title = stringResource(R.string.gallery_move_unlinked),
                            subtitle = null,
                            trailing = null,
                            onClick = onUnlink,
                        )
                    }
                }
                items(picks, key = { it.loadKey }) { pick ->
                    val plural = when (kind) {
                        GalleryKind.PHOTOS -> R.plurals.gallery_photo_count
                        GalleryKind.SCANS -> R.plurals.gallery_scan_count
                    }
                    val count = if (pick.count > 0) {
                        pluralStringResource(plural, pick.count, pick.count)
                    } else {
                        null
                    }
                    PickerRow(
                        title = pick.tripId,
                        subtitle = listOf(pick.route, pick.date).filter { it.isNotBlank() }.joinToString(" · "),
                        trailing = count,
                        onClick = { onPick(pick.loadKey) },
                    )
                }
                if (picks.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = stringResource(R.string.gallery_pick_load_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tc.TextSecondary,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerRow(title: String, subtitle: String?, trailing: String?, onClick: () -> Unit) {
    val tc = LocalTruckColors.current
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) {}
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = tc.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = tc.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                Text(text = trailing, style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary)
            }
        }
        HorizontalDivider(color = LocalBrandPalette.current.cardBorder)
    }
}
