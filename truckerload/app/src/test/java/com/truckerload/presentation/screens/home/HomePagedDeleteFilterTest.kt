package com.truckerload.presentation.screens.home

import androidx.paging.AsyncPagingDataDiffer
import androidx.paging.PagingData
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListUpdateCallback
import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomePagedDeleteFilterTest {

    @Test
    fun apply_hidesPendingDeleteIds() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val differ = AsyncPagingDataDiffer(
            diffCallback = loadDiff,
            updateCallback = noopUpdates,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
        )
        val keep = load("keep", "T-KEEP")
        val drop = load("drop", "T-DROP")

        differ.submitData(HomePagedDeleteFilter.apply(PagingData.from(listOf(keep, drop)), setOf("drop")))
        advanceUntilIdle()

        assertEquals(listOf("keep"), differ.snapshot().items.map { it.id })
    }

    @Test
    fun apply_keepsEveryRowWhenNothingIsPending() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val differ = AsyncPagingDataDiffer(
            diffCallback = loadDiff,
            updateCallback = noopUpdates,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
        )
        val first = load("a", "T-A")
        val second = load("b", "T-B")

        differ.submitData(HomePagedDeleteFilter.apply(PagingData.from(listOf(first, second)), emptySet()))
        advanceUntilIdle()

        assertEquals(listOf("a", "b"), differ.snapshot().items.map { it.id })
    }

    private fun load(id: String, tripId: String) = Load(
        id = id,
        tripId = tripId,
        date = "2026-12-06",
        totalRate = Money.fromDollars(2500.0),
        totalMiles = 850.0,
        pointA = "Garner, NC",
        pointB = "Dallas, TX",
        puCount = 1,
        delCount = 1,
        weekNumber = 50,
        year = 2026,
        rawMessage = "",
        parsedAt = 0L,
        updatedAt = 0L,
    )

    private companion object {
        val loadDiff = object : DiffUtil.ItemCallback<Load>() {
            override fun areItemsTheSame(oldItem: Load, newItem: Load): Boolean = oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: Load, newItem: Load): Boolean = oldItem == newItem
        }

        val noopUpdates = object : ListUpdateCallback {
            override fun onInserted(position: Int, count: Int) = Unit

            override fun onRemoved(position: Int, count: Int) = Unit

            override fun onMoved(fromPosition: Int, toPosition: Int) = Unit

            override fun onChanged(position: Int, count: Int, payload: Any?) = Unit
        }
    }
}
