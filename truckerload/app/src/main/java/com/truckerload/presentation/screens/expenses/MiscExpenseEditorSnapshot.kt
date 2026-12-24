package com.truckerload.presentation.screens.expenses

private const val SEP = "\u0000"

/**
 * Fingerprint of the editable expense fields, used to tell whether the driver changed anything since the
 * editor sheet opened (unsaved-changes guard). Validation and action errors are ignored.
 */
internal fun MiscExpenseEditorState.formSnapshot(): String = listOf(
    id.toString(),
    amountText,
    description,
    dateIso,
    category?.name.orEmpty(),
    reimbStatus.name,
    loadId.orEmpty(),
    receiptPhotoPath.orEmpty(),
).joinToString(SEP)
