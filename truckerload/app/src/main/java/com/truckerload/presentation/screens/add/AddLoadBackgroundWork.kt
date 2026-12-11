package com.truckerload.presentation.screens.add

import com.truckerload.data.repository.AiRepository
import com.truckerload.domain.model.Load
import com.truckerload.domain.parser.LoadBusinessDate
import com.truckerload.domain.parser.LoadDraftFields
import com.truckerload.domain.parser.LoadReview
import com.truckerload.domain.parser.LoadReviewAnalyzer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

internal data class PreparedLoadText(
    val text: String,
    val draft: LoadDraftFields,
    val review: LoadReview,
    /** The date is the pickup date because the document names no delivery date. */
    val pickupOnlyDate: Boolean = false,
)

/**
 * Parsing and review run off the main thread. Callers wait until broker templates
 * have been published so the first paste sees driver-taught labels.
 */
internal class AddLoadBackgroundWork(private val aiRepository: AiRepository) {
    private val templatesReady = CompletableDeferred<Unit>()

    fun markTemplatesReady() {
        if (!templatesReady.isCompleted) templatesReady.complete(Unit)
    }

    suspend fun parse(text: String): Result<Load> = withContext(Dispatchers.Default) {
        templatesReady.await()
        val clean = AddLoadInputPrep.cleanOrNull(text)
        if (clean == null) {
            Result.failure(IllegalArgumentException("unreadable"))
        } else {
            aiRepository.parseLoadFromUserInput(clean)
        }
    }

    suspend fun extract(text: String, fileName: String? = null): PreparedLoadText? = withContext(Dispatchers.Default) {
        templatesReady.await()
        val clean = AddLoadInputPrep.cleanOrNull(text) ?: return@withContext null
        val parsed = aiRepository.extractLoadFields(clean, fileName)
        // Section 0: a load counts on its delivery (finish) date, not the pickup date.
        val business = LoadBusinessDate.resolve(clean, parsed.date, System.currentTimeMillis(), LocalDate.now())
        val draft = if (business.date.isBlank()) parsed else parsed.copy(date = business.date)
        PreparedLoadText(
            text = clean,
            draft = draft,
            review = LoadReviewAnalyzer.analyze(clean, draft),
            pickupOnlyDate = business.pickupOnly,
        )
    }
}
