package com.truckerload.presentation.screens.home

import androidx.paging.LoadState

/**
 * When the Home skeleton may leave.
 *
 * Paged filters publish an empty in-memory list immediately
 * ([HomeScopedLoadQuery] returns `flowOf(emptyList())`). That emit is not the first page.
 * A [PagingData] wrapper can also arrive before Room returns a page; only a settled
 * refresh load state means the first page is in.
 */
internal object HomeInitialLoadGate {
    fun acceptRoomSnapshot(usesRoomPaging: Boolean, loadsEmpty: Boolean): Boolean = !(usesRoomPaging && loadsEmpty)

    fun pagingRefreshSettled(refresh: LoadState, itemCount: Int, appendEndReached: Boolean): Boolean = when (refresh) {
        is LoadState.Loading -> false
        is LoadState.Error -> true
        is LoadState.NotLoading -> itemCount > 0 || appendEndReached
    }
}
