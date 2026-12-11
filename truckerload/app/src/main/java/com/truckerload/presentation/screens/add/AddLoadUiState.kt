package com.truckerload.presentation.screens.add

import com.truckerload.domain.model.EquipmentType
import com.truckerload.domain.model.Load
import com.truckerload.domain.parser.FieldConfidence
import com.truckerload.domain.parser.LoadCompleteness
import com.truckerload.domain.parser.LoadField
import com.truckerload.domain.parser.LoadReview
import com.truckerload.sync.LoadAlarmPlanner

data class LoadAlarmPromptState(
    val loadId: String,
    val tripId: String,
    val pickupMillis: Long,
    val availablePresets: List<LoadAlarmPlanner.Preset>,
    val showCustomPicker: Boolean = false,
    val customError: String? = null,
)

data class AddLoadUiState(
    val mode: AddLoadInputMode = AddLoadInputMode.MANUAL,
    val rawText: String = "",
    val manual: ManualLoadFields = ManualLoadFields(),
    val documentName: String? = null,
    val isExtractingDocument: Boolean = false,
    val error: String? = null,
    val isSaving: Boolean = false,
    val savedLoad: Load? = null,
    val alarmPrompt: LoadAlarmPromptState? = null,
    val previewLoad: Load? = null,
    val isParsingPreview: Boolean = false,
    val previewHint: String? = null,
    val equipmentType: EquipmentType? = null,
    /** Gaps in the imported draft; drives the review card. */
    val completeness: LoadCompleteness? = null,
    /** Confidence, warnings, broker and windows of the last imported text; null for typed loads. */
    val review: LoadReview? = null,
    /** Set when save is held back until the driver confirms an incomplete load. */
    val confirmIncomplete: LoadCompleteness? = null,
    /** Set when save would overwrite a load that already uses this Trip ID. */
    val existingTripId: String? = null,
    val replaceExistingTrip: Boolean = false,
    /** The imported date is the pickup date; the review asks for the delivery date. */
    val pickupOnlyDate: Boolean = false,
    val showFieldErrors: Boolean = false,
    val fieldErrorNonce: Int = 0,
    val draftBaseline: String? = null,
) {
    fun draftSignature(): String = FormDraft.addLoad(
        mode = mode.name,
        rawText = AddLoadRawDraftStore.signatureToken(rawText),
        tripId = manual.tripId,
        date = manual.date,
        rate = manual.rate,
        miles = manual.miles,
        points = manual.allPoints(),
        equipment = equipmentType?.name.orEmpty(),
        documentName = documentName.orEmpty(),
    )

    val isDirty: Boolean get() = FormDraft.isDirty(draftBaseline, draftSignature())
}

/** A field the driver edited by hand is no longer "please check". */
internal fun LoadReview.afterEdit(before: ManualLoadFields, after: ManualLoadFields): LoadReview {
    val edited = buildSet {
        if (before.rate != after.rate) add(LoadField.RATE)
        if (before.miles != after.miles) add(LoadField.MILES)
        if (before.pointA != after.pointA) add(LoadField.PICKUP)
        if (before.pointB != after.pointB) add(LoadField.DELIVERY)
        if (before.tripId != after.tripId) add(LoadField.TRIP_ID)
        if (before.date != after.date) add(LoadField.DATE)
    }
    if (edited.isEmpty()) return this
    return copy(confidence = confidence + edited.associateWith { FieldConfidence.HIGH })
}
