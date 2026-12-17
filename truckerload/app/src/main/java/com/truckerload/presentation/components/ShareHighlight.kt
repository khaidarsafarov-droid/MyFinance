package com.truckerload.presentation.components

import androidx.compose.runtime.staticCompositionLocalOf

/** Load ids just imported from the share sheet. Cards with these ids draw a gold border. */
val LocalShareHighlightLoadIds = staticCompositionLocalOf { emptySet<String>() }

/**
 * True inside the list pane of the two-pane journal (8#11). There the journal uses the full
 * phone list (filters, week headers, swipe-to-delete, compact toggle) in one column.
 */
val LocalJournalSplitList = staticCompositionLocalOf { false }
