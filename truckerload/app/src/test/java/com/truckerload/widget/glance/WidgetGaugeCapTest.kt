package com.truckerload.widget.glance

import com.truckerload.widget.WidgetHudBitmaps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetGaugeCapTest {

    @Test
    fun exactMode_capsGaugeAt240px() {
        val (width, _) = WidgetHudBitmaps.gaugePx(widthDp = 360f, heightDp = 280f, density = 4f)
        assertEquals(WidgetHudBitmaps.MAX_GAUGE_PX, width)
        assertTrue(width <= 240)
    }

    @Test
    fun responsiveMode_capsGaugeBetween160And180px() {
        val (width, _) = WidgetHudBitmaps.gaugePx(
            widthDp = 360f,
            heightDp = 280f,
            density = 4f,
            maxPx = WidgetHudBitmaps.RESPONSIVE_GAUGE_PX,
        )
        assertEquals(168, width)
        assertTrue(width in 160..180)
    }

    @Test
    fun responsiveSizes_areTheThreeCanonicalCells() {
        assertEquals(3, CabinResponsiveSizes.size)
        assertEquals(setOf(CabinSize2x2, CabinSize4x2, CabinSize4x3), CabinResponsiveSizes)
    }
}
