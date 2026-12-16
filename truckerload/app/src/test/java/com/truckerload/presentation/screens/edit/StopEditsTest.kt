package com.truckerload.presentation.screens.edit

import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.StopType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class StopEditsTest {
    private fun stop(n: Int, type: StopType, address: String) = Stop(n, "L", n, type, null, null, "", "", null, address, "", "", "")

    private val route = listOf(
        stop(1, StopType.PU, "A"),
        stop(2, StopType.PU, "B"),
        stop(1, StopType.DEL, "C"),
    )

    @Test
    fun endpointsAreNotEditedHere() {
        assertSame(route, StopEdits.setAddress(route, 0, "X"))
        assertSame(route, StopEdits.toggleType(route, 2))
    }

    @Test
    fun middleAddressChanges() {
        assertEquals("B2", StopEdits.setAddress(route, 1, "B2")[1].fullAddress)
    }

    @Test
    fun toggleFlipsTypeAndRenumbers() {
        val next = StopEdits.toggleType(route, 1)
        assertEquals(listOf(StopType.PU, StopType.DEL, StopType.DEL), next.map { it.type })
        assertEquals(listOf(1, 1, 2), next.map { it.stopNumber })
    }
}
