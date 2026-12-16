package com.truckerload.presentation.screens.add

import com.truckerload.domain.model.DeadheadMiles
import com.truckerload.domain.model.Load
import com.truckerload.domain.units.MeasurementUnits

/**
 * GB-137 area 1 #7 / #8: imported, pasted, and partially parsed text all land in the same
 * Manual review form with the analyzer's flags, instead of saving straight past them.
 */
internal fun needsReview(prepared: PreparedLoadText): Boolean =
    prepared.review.flags.isNotEmpty() || prepared.review.lowConfidence.isNotEmpty()

/** The Manual form filled from [prepared], with the review card and an optional banner message. */
internal fun AddLoadUiState.withReview(
    prepared: PreparedLoadText,
    fallbackDate: String,
    error: String?,
): AddLoadUiState {
    val fields = ManualLoadFields.fromDraft(prepared.draft, manual.date.ifBlank { fallbackDate })
    return copy(
        isSaving = false,
        mode = AddLoadInputMode.MANUAL,
        manual = fields,
        completeness = fields.completeness(),
        review = prepared.review,
        confirmIncomplete = null,
        previewLoad = null,
        previewHint = null,
        isParsingPreview = false,
        error = error,
    )
}

/** Empty miles typed on the Manual form (display unit), stored on the new load (GB-137 area 1 #11). */
internal fun Load.withDeadhead(fields: ManualLoadFields): Load =
    copy(deadheadMiles = DeadheadMiles.normalize(MeasurementUnits.storedDistance(fields.parsedDeadhead())))
