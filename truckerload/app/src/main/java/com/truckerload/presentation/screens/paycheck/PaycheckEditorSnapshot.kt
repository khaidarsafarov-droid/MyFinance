package com.truckerload.presentation.screens.paycheck

private const val SEP = "\u0000"

/**
 * Fingerprint of the editable paycheck fields, used to tell whether the driver changed anything since the
 * edit sheet opened (unsaved-changes guard). Validation, attach and action errors are ignored.
 */
internal fun PaycheckEditorState.formSnapshot(): String = listOf(
    paycheck.id.toString(),
    netText,
    details.gross,
    details.deductions,
    details.miles,
    details.company,
    details.notes,
    depositDate.toString(),
    sourceFileName.orEmpty(),
    sourceFilePath.orEmpty(),
).joinToString(SEP)
