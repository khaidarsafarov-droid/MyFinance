package com.truckerload.presentation.screens.home

import androidx.compose.ui.unit.dp

/**
 * Extra space under the last Home item. The phone scaffold already keeps the list clear of the
 * floating bottom bar; this adds the extended "Add load" FAB (56 dp) plus a 32 dp gap, so the
 * last card, the checklist and the empty state are never covered by the FAB.
 */
internal val HomeBottomClearance = 88.dp
