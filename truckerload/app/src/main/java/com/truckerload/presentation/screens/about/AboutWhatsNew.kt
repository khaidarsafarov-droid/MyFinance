package com.truckerload.presentation.screens.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.motion.DepthModalBottomSheet
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.components.TlButton as Button

/** Lines of the "What's new" sheet (icon, text). Same four topics as the iOS sheet. */
internal val WhatsNewItems: List<Pair<ImageVector, Int>> = listOf(
    AppIcons.Settings to R.string.about_whats_new_settings,
    AppIcons.PhotoLibrary to R.string.about_whats_new_gallery,
    AppIcons.Edit to R.string.about_whats_new_feedback,
    AppIcons.Search to R.string.about_whats_new_guide,
)

/** About → What's new: a short list of what changed in the drawer screens, closed with Done. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AboutWhatsNewSheet(onDismiss: () -> Unit) {
    val tc = LocalTruckColors.current
    DepthModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LocalBrandPalette.current.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.about_whats_new_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = tc.TextPrimary,
                modifier = Modifier.semantics { heading() },
            )
            WhatsNewItems.forEach { (icon, text) ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                    Icon(icon, contentDescription = null, tint = tc.AccentPrimary, modifier = Modifier.size(24.dp))
                    Text(
                        text = stringResource(text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tc.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.improve_done))
            }
        }
    }
}
