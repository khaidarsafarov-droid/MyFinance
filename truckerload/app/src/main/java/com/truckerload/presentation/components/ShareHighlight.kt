package com.truckerload.presentation.components

import androidx.compose.runtime.staticCompositionLocalOf

/** Load ids just imported from the share sheet. Cards with these ids draw a gold border. */
val LocalShareHighlightLoadIds = staticCompositionLocalOf { emptySet<String>() }

/**
 * Load opened in the right pane of the two-pane journal (8#10). Its card in the list gets a
 * 1.5 dp gold border and a light gold tint. Null outside the split or when nothing is open.
 */
val LocalSelectedLoadId = staticCompositionLocalOf<String?> { null }
