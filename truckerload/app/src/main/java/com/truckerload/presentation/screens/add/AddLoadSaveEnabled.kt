package com.truckerload.presentation.screens.add

// One parameter per line keeps detekt's 120-column limit; ktlint would join it into 130 columns.
@Suppress("ktlint:standard:function-signature")
internal fun addLoadSaveEnabled(
    mode: AddLoadInputMode,
    isSaving: Boolean,
    isExtractingDocument: Boolean,
    rawText: String,
): Boolean {
    if (isSaving || isExtractingDocument) return false
    return when (mode) {
        AddLoadInputMode.MANUAL -> true

        AddLoadInputMode.PASTE -> rawText.isNotBlank()

        // A picked file that could not be read is not a load: save waits for recognized text.
        AddLoadInputMode.DOCUMENT -> rawText.isNotBlank()
    }
}
