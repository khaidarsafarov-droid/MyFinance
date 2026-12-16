package com.truckerload.presentation.screens.add

import com.truckerload.domain.parser.FieldConfidence
import com.truckerload.domain.parser.LoadDraftFields
import com.truckerload.domain.parser.LoadField
import com.truckerload.domain.parser.LoadReview
import com.truckerload.domain.parser.ReviewFlag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddLoadReviewSupportTest {
    private val draft = LoadDraftFields(rate = "2500", pointA = "Dallas, TX", pointB = "Atlanta, GA")

    private fun prepared(flags: Set<ReviewFlag> = emptySet(), low: Set<LoadField> = emptySet()): PreparedLoadText {
        val confidence = low.associateWith { FieldConfidence.LOW }
        return PreparedLoadText("text", draft, LoadReview(confidence, flags, null, null, null))
    }

    @Test
    fun cleanParseSkipsReview() {
        assertFalse(needsReview(prepared()))
    }

    @Test
    fun analyzerFlagRoutesPasteToReview() {
        assertTrue(needsReview(prepared(flags = setOf(ReviewFlag.RPM_LOW))))
    }

    @Test
    fun lowConfidenceFieldRoutesPasteToReview() {
        assertTrue(needsReview(prepared(low = setOf(LoadField.RATE))))
    }

    @Test
    fun withReviewFillsManualFormAndKeepsDate() {
        val state = AddLoadUiState(
            mode = AddLoadInputMode.PASTE,
            manual = ManualLoadFields(date = "2026-12-01"),
            isSaving = true,
        )
        val review = prepared(flags = setOf(ReviewFlag.REVISED))

        val next = state.withReview(review, fallbackDate = "2026-12-16", error = "check")

        assertEquals(AddLoadInputMode.MANUAL, next.mode)
        assertEquals("2026-12-01", next.manual.date)
        assertEquals(review.review, next.review)
        assertFalse(next.isSaving)
        assertNull(next.previewLoad)
        assertEquals("check", next.error)
    }
}
