package com.truckerload.presentation.screens.add

internal fun addLoadSaveEnabled(
    mode: AddLoadInputMode,
    isSaving: Boolean,
    isExtractingDocument: Boolean,
    rawText: String,
    documentName: String?,
): Boolean {
    if (isSaving || isExtractingDocument) return false
    return when (mode) {
        AddLoadInputMode.MANUAL -> true
        AddLoadInputMode.PASTE -> rawText.isNotBlank()
        AddLoadInputMode.DOCUMENT -> !documentName.isNullOrBlank() || rawText.isNotBlank()
    }
}
