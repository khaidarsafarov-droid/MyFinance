package com.truckerload.presentation.screens.add

import com.truckerload.data.repository.AiRepository
import com.truckerload.domain.model.Load
import com.truckerload.domain.parser.LoadDraftFields
import com.truckerload.domain.parser.LoadReview
import com.truckerload.domain.parser.LoadReviewAnalyzer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class PreparedLoadText(val text: String, val draft: LoadDraftFields, val review: LoadReview)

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
        val draft = aiRepository.extractLoadFields(clean, fileName)
        PreparedLoadText(text = clean, draft = draft, review = LoadReviewAnalyzer.analyze(clean, draft))
    }
}
