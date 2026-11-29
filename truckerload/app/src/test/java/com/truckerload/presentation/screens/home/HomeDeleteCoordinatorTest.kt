package com.truckerload.presentation.screens.home

import android.app.Application
import com.truckerload.data.repository.LoadRepository
import com.truckerload.domain.model.Load
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class HomeDeleteCoordinatorTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val deletedIds = mutableListOf<String>()
    private val overlay = MutableStateFlow<Map<String, Load>>(emptyMap())
    private lateinit var loadRepository: LoadRepository
    private lateinit var coordinator: HomeDeleteCoordinator

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        deletedIds.clear()
        overlay.value = emptyMap()
        loadRepository = mock()
        loadRepository.stub {
            onBlocking { deleteLoad(any()) } doAnswer { inv: org.mockito.invocation.InvocationOnMock ->
                deletedIds += inv.getArgument<String>(0)
                Unit
            }
        }
        val app: Application = RuntimeEnvironment.getApplication()
        val scope = CoroutineScope(dispatcher)
        coordinator = HomeDeleteCoordinator(
            app = app,
            loadRepository = loadRepository,
            scope = scope,
            commitScope = scope,
            optimisticOverlay = overlay,
            tripIdOf = { null },
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun onRoomLoads_keepsMarkerWhileLoadStillInSnapshot() {
        coordinator.request("load-1")
        assertEquals(setOf("load-1"), coordinator.pendingDeleteIds.value)

        coordinator.onRoomLoads(setOf("load-1", "load-2"))

        assertEquals(setOf("load-1"), coordinator.pendingDeleteIds.value)
        assertEquals("load-1", coordinator.undoDeleteLoadId.value)
        assertTrue(deletedIds.isEmpty())
    }

    @Test
    fun onRoomLoads_keepsUndoTargetWhenFilteredSnapshotOmitsIt() {
        coordinator.request("load-1")

        coordinator.onRoomLoads(setOf("load-2"))

        assertEquals(setOf("load-1"), coordinator.pendingDeleteIds.value)
        assertEquals("load-1", coordinator.undoDeleteLoadId.value)
        assertTrue(deletedIds.isEmpty())
    }

    @Test
    fun onRoomLoads_dropsMarkerAfterCommitWhenRowLeftRoom() = runTest(dispatcher) {
        coordinator.request("load-1")
        coordinator.confirm("load-1")
        assertTrue(deletedIds.contains("load-1"))

        coordinator.onRoomLoads(setOf("load-2"))

        assertTrue(coordinator.pendingDeleteIds.value.isEmpty())
        assertNull(coordinator.undoDeleteLoadId.value)
    }

    @Test
    fun confirm_explicitId_doesNotCommitANewerUndoTarget() = runTest(dispatcher) {
        coordinator.request("load-1")
        coordinator.request("load-2")
        // request(load-2) already commits load-1
        assertEquals(listOf("load-1"), deletedIds)

        coordinator.confirm("load-1")

        assertEquals(listOf("load-1"), deletedIds)
        assertEquals("load-2", coordinator.undoDeleteLoadId.value)
        assertTrue(deletedIds.contains("load-1"))
        assertEquals(setOf("load-2"), coordinator.pendingDeleteIds.value)
    }

    @Test
    fun confirm_explicitId_commitsThatLoad() = runTest(dispatcher) {
        coordinator.request("load-2")

        coordinator.confirm("load-2")

        assertEquals(listOf("load-2"), deletedIds)
        assertNull(coordinator.undoDeleteLoadId.value)
    }
}
