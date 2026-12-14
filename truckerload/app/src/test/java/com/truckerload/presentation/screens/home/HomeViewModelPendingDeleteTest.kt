package com.truckerload.presentation.screens.home

import android.app.Application
import android.database.sqlite.SQLiteException
import com.truckerload.data.local.DeletedLoadLedger
import com.truckerload.data.repository.LoadRepository
import com.truckerload.domain.model.Load
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class HomeViewModelPendingDeleteTest {

    private val loadsFlow = MutableStateFlow<List<Load>>(emptyList())
    private val dispatcher = UnconfinedTestDispatcher()
    private val deletedIds = mutableListOf<String>()
    private lateinit var loadRepository: LoadRepository
    private lateinit var app: Application
    private lateinit var viewModel: HomeViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        deletedIds.clear()
        loadRepository = mock()
        app = RuntimeEnvironment.getApplication()
        whenever(loadRepository.watchLoads()).thenReturn(loadsFlow)
        whenever(loadRepository.getLoadsByWeek(any(), any())).thenReturn(loadsFlow)
        whenever(loadRepository.getLoadsByDateRange(any(), any())).thenReturn(loadsFlow)
        loadRepository.stub {
            onBlocking { deleteLoad(any()) } doAnswer { inv: org.mockito.invocation.InvocationOnMock ->
                deletedIds += inv.getArgument<String>(0)
                Unit
            }
        }
        viewModel = HomeViewModel(loadRepository, app, CoroutineScope(dispatcher))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /**
     * requestDeleteLoad checks attachments/disputes on Dispatchers.IO before the soft delete,
     * so wait until the undo state (or the confirm guard) settles.
     */
    private fun requestDelete(id: String, tripId: String? = null) {
        viewModel.requestDeleteLoad(id, tripId)
        if (id.isBlank()) return
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline &&
            viewModel.deleteGuard.value == null &&
            (id.isBlank() || id !in DeletedLoadLedger.pendingHardDeleteIds(app))
        ) {
            Thread.sleep(20)
        }
    }

    @Test
    fun requestDeleteLoad_setsUndoDeleteLoadId() {
        requestDelete("load-1")
        assertEquals("load-1", viewModel.undoDeleteLoadId.value)
        assertNull(viewModel.pendingDeleteConfirmId.value)
        assertTrue(deletedIds.isEmpty())
    }

    @Test
    fun requestDeleteLoad_blank_isIgnored() {
        requestDelete("  ")
        assertNull(viewModel.undoDeleteLoadId.value)
    }

    @Test
    fun undoDeleteLoad_clearsPendingAndBumpsSwipeGeneration() {
        requestDelete("load-1")
        val genBefore = viewModel.swipeSettleGeneration.value

        viewModel.undoDeleteLoad()

        assertNull(viewModel.undoDeleteLoadId.value)
        assertTrue(viewModel.swipeSettleGeneration.value > genBefore)
        assertTrue(deletedIds.isEmpty())
    }

    @Test
    fun dismissDeleteLoad_undoesPendingSoftDelete() {
        requestDelete("load-1")
        val genBefore = viewModel.swipeSettleGeneration.value

        viewModel.dismissDeleteLoad()

        assertNull(viewModel.undoDeleteLoadId.value)
        assertTrue(viewModel.swipeSettleGeneration.value > genBefore)
        assertTrue(deletedIds.isEmpty())
    }

    @Test
    fun confirmDeleteLoad_clearsPendingAndDeletes() = runTest(dispatcher) {
        requestDelete("load-1")

        viewModel.confirmDeleteLoad()

        assertNull(viewModel.undoDeleteLoadId.value)
        assertEquals(listOf("load-1"), deletedIds)
    }

    @Test
    fun confirmDeleteLoad_withoutPending_isNoOp() = runTest(dispatcher) {
        viewModel.confirmDeleteLoad()
        assertTrue(deletedIds.isEmpty())
    }

    @Test
    fun confirmDeleteLoad_failure_surfacesDeleteError() = runTest(dispatcher) {
        loadRepository.stub {
            onBlocking { deleteLoad(any()) } doThrow SQLiteException("db locked")
        }
        requestDelete("load-1")

        viewModel.confirmDeleteLoad()

        assertEquals("db locked", viewModel.deleteError.value)
        assertTrue(viewModel.swipeSettleGeneration.value >= 1)
    }

    @Test
    fun requestDeleteLoad_recordsTripIdFromTheCard() {
        requestDelete("load-trip", "T-116KYL6KW")

        assertEquals("load-trip", viewModel.undoDeleteLoadId.value)
        assertTrue(DeletedLoadLedger.pendingHardDeleteIds(app).contains("load-trip"))
        assertTrue(DeletedLoadLedger.blockedTripIds(app).contains("T-116KYL6KW"))
        assertTrue(deletedIds.isEmpty())
    }

    @Test
    fun undoDeleteLoad_clearsRecordedTripId() {
        requestDelete("load-undo-trip", "T-UNDO-116")

        viewModel.undoDeleteLoad()

        assertFalse(DeletedLoadLedger.pendingHardDeleteIds(app).contains("load-undo-trip"))
        assertFalse(DeletedLoadLedger.blockedTripIds(app).contains("T-UNDO-116"))
    }

    @Test
    fun emptyPagedSnapshot_doesNotFinishInitialLoadUntilPagingSettles() = runTest(dispatcher) {
        val loading = mutableListOf<Boolean>()
        val job = launch { viewModel.isInitialLoading.collect { loading += it } }

        assertTrue(viewModel.isInitialLoading.value)

        viewModel.onRoomPagingInitialSettled()

        assertFalse(viewModel.isInitialLoading.value)
        assertTrue(loading.contains(false))
        job.cancel()
    }

    @Test
    fun leavingHome_commitsPendingDeleteSoItCannotReappear() = runTest(dispatcher) {
        requestDelete("load-1")
        assertTrue(deletedIds.isEmpty())

        viewModel.commitPendingDeletesNow()

        assertEquals(listOf("load-1"), deletedIds)
        assertNull(viewModel.undoDeleteLoadId.value)
    }
}
