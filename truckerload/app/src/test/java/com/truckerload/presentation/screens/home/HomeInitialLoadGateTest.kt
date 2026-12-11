package com.truckerload.presentation.screens.home

import androidx.paging.LoadState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeInitialLoadGateTest {

    @Test
    fun emptyPagedSnapshot_isNotTheFirstPage() {
        assertFalse(HomeInitialLoadGate.acceptRoomSnapshot(usesRoomPaging = true, loadsEmpty = true))
    }

    @Test
    fun populatedPagedSnapshot_canFinishInitialLoad() {
        assertTrue(HomeInitialLoadGate.acceptRoomSnapshot(usesRoomPaging = true, loadsEmpty = false))
    }

    @Test
    fun emptyInMemorySnapshot_finishesInitialLoad() {
        assertTrue(HomeInitialLoadGate.acceptRoomSnapshot(usesRoomPaging = false, loadsEmpty = true))
    }

    @Test
    fun loadingRefresh_keepsTheSkeleton() {
        assertFalse(
            HomeInitialLoadGate.pagingRefreshSettled(
                refresh = LoadState.Loading,
                itemCount = 0,
                appendEndReached = false,
            ),
        )
    }

    @Test
    fun notLoadingWithoutAPage_keepsTheSkeleton() {
        assertFalse(
            HomeInitialLoadGate.pagingRefreshSettled(
                refresh = LoadState.NotLoading(endOfPaginationReached = false),
                itemCount = 0,
                appendEndReached = false,
            ),
        )
    }

    @Test
    fun emptyFirstPage_finishesInitialLoad() {
        assertTrue(
            HomeInitialLoadGate.pagingRefreshSettled(
                refresh = LoadState.NotLoading(endOfPaginationReached = true),
                itemCount = 0,
                appendEndReached = true,
            ),
        )
    }

    @Test
    fun firstPageWithRows_finishesInitialLoad() {
        assertTrue(
            HomeInitialLoadGate.pagingRefreshSettled(
                refresh = LoadState.NotLoading(endOfPaginationReached = false),
                itemCount = 2,
                appendEndReached = false,
            ),
        )
    }
}
