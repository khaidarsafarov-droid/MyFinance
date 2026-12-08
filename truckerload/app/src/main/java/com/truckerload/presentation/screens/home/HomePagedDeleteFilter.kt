package com.truckerload.presentation.screens.home

import androidx.paging.PagingData
import androidx.paging.filter
import com.truckerload.domain.model.Load

/**
 * Room paging does not see the in-memory Undo window. Hide those ids on the
 * [PagingData] so a swiped card leaves the journal before the hard delete.
 */
internal object HomePagedDeleteFilter {
    fun apply(paging: PagingData<Load>, pendingIds: Set<String>): PagingData<Load> {
        if (pendingIds.isEmpty()) return paging
        return paging.filter { load -> load.id !in pendingIds }
    }
}
