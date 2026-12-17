package com.truckerload.presentation.screens.add

import com.truckerload.data.repository.LoadRepository
import com.truckerload.data.repository.ScanRepository
import com.truckerload.domain.model.Load
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Copies the imported rate con next to the saved load before Add Load reports success
 * (GB-137 area 1 #3). NonCancellable: leaving the screen cancels viewModelScope, and that must
 * not cut a multi-page PDF copy in half. Returns the load with its rateConFileName filled in.
 */
internal suspend fun LoadSourceDocument.attachBeforeClose(
    stored: Load,
    text: String,
    scanRepository: ScanRepository?,
    loadRepository: LoadRepository,
): Load = withContext(Dispatchers.IO + NonCancellable) {
    val fileName = attach(stored.id, text, scanRepository)
    val saved = if (fileName != null && stored.rateConFileName == null) {
        loadRepository.getLoadById(stored.id)
    } else {
        null
    }
    if (saved != null) {
        // The rate con file stays with the load (Room 51 rateConFileName).
        loadRepository.updateLoad(saved.copy(rateConFileName = fileName))
        stored.copy(rateConFileName = fileName)
    } else {
        stored
    }
}
