package com.truckerload.presentation.screens.home

import com.truckerload.domain.filter.LoadFilter

/**
 * When Home should use Room [androidx.paging] for the journal list
 * instead of an in-memory filter over a hydrated snapshot.
 *
 * Day/month filters stay in-memory after a scoped PU–DEL overlap query
 * so spanning trips match header totals and calendar day selection.
 */
internal object HomeRoomPagingPolicy {
    /**
     * Paged journals draw from Room, and the in-memory list is empty there.
     * An optimistic row would survive a detail-screen delete and reappear
     * on Today / Date / Month until the process restarts.
     */
    fun acceptsOptimistic(filter: LoadFilter, selectedYear: Int?): Boolean =
        !usesRoomPaging(filter, selectedYear)

    fun usesRoomPaging(filter: LoadFilter, selectedYear: Int?): Boolean {
        // ALL and calendar weeks are hydrated in memory so the list can show week headers.
        if (filter == LoadFilter.ALL || filter == LoadFilter.CALENDAR_WEEK) return false
        if (selectedYear != null) return false
        return when (filter) {
            LoadFilter.THIS_WEEK,
            LoadFilter.LAST_WEEK,
            LoadFilter.DISPUTE,
            -> true
            else -> false
        }
    }
}
