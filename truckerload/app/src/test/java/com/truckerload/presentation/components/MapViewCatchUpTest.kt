package com.truckerload.presentation.components

import androidx.lifecycle.Lifecycle
import org.junit.Assert.assertEquals
import org.junit.Test

class MapViewCatchUpTest {

    @Test
    fun resumedActivityStillStartsTheMap() {
        assertEquals(
            listOf(Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME),
            mapViewCatchUp(Lifecycle.State.RESUMED),
        )
        assertEquals(listOf(Lifecycle.Event.ON_START), mapViewCatchUp(Lifecycle.State.STARTED))
        assertEquals(emptyList<Lifecycle.Event>(), mapViewCatchUp(Lifecycle.State.CREATED))
    }
}
