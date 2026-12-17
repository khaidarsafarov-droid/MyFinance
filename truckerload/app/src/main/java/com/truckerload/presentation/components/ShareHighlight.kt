package com.truckerload.presentation.components

import androidx.compose.runtime.staticCompositionLocalOf

/** Load ids just imported from the share sheet. Cards with these ids draw a gold border. */
val LocalShareHighlightLoadIds = staticCompositionLocalOf { emptySet<String>() }

/**
 * True inside the list pane of the two-pane journal (8#11). There the journal uses the full
 * phone list (filters, week headers, swipe-to-delete, compact toggle) in one column.
 */
val LocalJournalSplitList = staticCompositionLocalOf { false }

/**
 * Load opened in the right pane of the two-pane journal (8#10). Its card in the list gets a
 * 1.5 dp gold border and a light gold tint. Null outside the split or when nothing is open.
 */
val LocalSelectedLoadId = staticCompositionLocalOf<String?> { null }
