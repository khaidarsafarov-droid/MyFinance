package com.truckerload.presentation.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * Unsaved-changes guard for a form in a [TlModalBottomSheet], the sheet counterpart of [rememberFormBack].
 *
 * Pass [sheetState] to the sheet and use [requestClose] for its `onDismissRequest` and Cancel button:
 * - swipe down and a scrim tap go through [SheetState]'s `confirmValueChange`, which vetoes [SheetValue.Hidden]
 *   while the form is dirty and asks "Discard changes?" instead;
 * - system Back (and predictive back) hides the sheet only if allowed, then always calls `onDismissRequest`,
 *   so [requestClose] applies the same dirty check;
 * - a clean form closes at once, and confirming Discard calls the original close action.
 */
@Stable
@OptIn(ExperimentalMaterial3Api::class)
class SheetDiscardGuard internal constructor(val sheetState: SheetState, private val onRequestClose: () -> Unit) {
    /** Close request from the sheet, the scrim, system Back or Cancel; asks first when the form is dirty. */
    fun requestClose() = onRequestClose()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberSheetDiscardGuard(isDirty: Boolean, onDismiss: () -> Unit): SheetDiscardGuard {
    val dirtyState = rememberUpdatedState(isDirty)
    val dismissState = rememberUpdatedState(onDismiss)
    var showDiscard by rememberSaveable { mutableStateOf(false) }
    // Stable lambda: rememberModalBottomSheetState keys on confirmValueChange, so it must not change.
    val confirmValueChange = remember {
        { value: SheetValue ->
            val blocked = value == SheetValue.Hidden && dirtyState.value
            if (blocked) showDiscard = true
            !blocked
        }
    }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = confirmValueChange,
    )
    val guard = remember(sheetState) {
        SheetDiscardGuard(sheetState) {
            if (dirtyState.value) showDiscard = true else dismissState.value()
        }
    }
    if (showDiscard) {
        DiscardChangesDialog(
            onKeepEditing = { showDiscard = false },
            onDiscard = {
                showDiscard = false
                dismissState.value()
            },
        )
    }
    return guard
}

/**
 * True when [snapshot] (a fingerprint of the form's editable fields) differs from the one captured when the
 * form first appeared. The first value survives rotation through [rememberSaveable].
 */
@Composable
fun rememberSnapshotDirty(snapshot: String): Boolean {
    val initial = rememberSaveable { snapshot }
    return snapshot != initial
}
