package com.truckerload.presentation.screens.gallery

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.components.ElasticPillSelector

@Composable
internal fun GalleryTabRow(tab: GalleryKind, onTab: (GalleryKind) -> Unit, photoCount: Int?, scanCount: Int?) {
    val labels = GalleryKind.entries.map { kind ->
        val name = stringResource(
            if (kind == GalleryKind.PHOTOS) R.string.gallery_tab_photos else R.string.gallery_tab_scans,
        )
        val count = if (kind == GalleryKind.PHOTOS) photoCount else scanCount
        if (count != null) "$name ($count)" else name
    }
    ElasticPillSelector(
        labels = labels,
        selectedIndex = GalleryKind.entries.indexOf(tab).coerceAtLeast(0),
        onSelect = { onTab(GalleryKind.entries[it]) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
