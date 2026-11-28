package com.truckerload.presentation.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LoadSharedElementTest {

    @Test
    fun loadSharedBoundsKey_isStableAndDistinctPerLoad() {
        assertEquals("load-bounds-abc", loadSharedBoundsKey("abc"))
        assertEquals(loadSharedBoundsKey("abc"), loadSharedBoundsKey("abc"))
        assertNotEquals(loadSharedBoundsKey("a"), loadSharedBoundsKey("b"))
    }

    @Test
    fun sharedElementEnterExit_respectReduceMotion() {
        assertTrue(motionDurationMs(reduceMotion = true, normalMs = 220) == 0)
        assertTrue(motionDurationMs(reduceMotion = false, normalMs = 220) == 220)
        assertNotNull(navSharedElementEnter(reduceMotion = false))
        assertNotNull(navSharedElementExit(reduceMotion = true))
    }

    @Test
    fun sharedBounds_usesLoadCardRadiusAndMotionPushDuration() {
        assertEquals(320, MotionPushDurationMs)
        val source = readMainSource("com/truckerload/presentation/theme/LoadSharedElement.kt")
        assertTrue(source.contains("RoundedCornerShape(22.dp)"))
        assertTrue(source.contains("MotionPushDurationMs"))
        assertTrue(source.contains("MotionEasingEmphasizedDecelerate"))
        assertTrue(source.contains("reduceMotion"))
        assertFalse(source.contains("BentoGlassTheme.CardRadius"))
        assertFalse(source.contains("durationMillis = 450"))
    }

    private fun readMainSource(path: String): String {
        val candidates = listOf(
            File("src/main/java/$path"),
            File("app/src/main/java/$path"),
            File("truckerload/app/src/main/java/$path"),
        )
        return candidates.firstOrNull(File::isFile)?.readText()
            ?: error("Missing source $path")
    }
}
