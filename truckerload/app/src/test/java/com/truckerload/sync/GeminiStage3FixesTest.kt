@file:Suppress("ktlint")

package com.truckerload.sync

import com.truckerload.data.repository.crowd.weeklyRpmDollars
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.time.ZonedDateTime
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit


/** Stage 3: Crowd RPM units, thread-safe alarm time label, no unreachable duplicate cancellation catches. */
class GeminiStage3FixesTest {

    @Test
    fun crowdRpm_convertsCentsToDollarsPerMile() {
        assertEquals(2.5, weeklyRpmDollars(totalRevenueCents = 250_000L, totalMiles = 1_000.0), 1e-9)
        assertEquals(0.0, weeklyRpmDollars(totalRevenueCents = 250_000L, totalMiles = 0.0), 0.0)
    }

    @Test
    fun alarmLabel_isStableAcrossThreads() {
        val zone = ZoneId.of("America/New_York")
        val millis = ZonedDateTime.of(2026, 3, 4, 7, 5, 0, 0, zone).toInstant().toEpochMilli()
        val zoned = Instant.ofEpochMilli(millis).atZone(zone)
        val expectedLabel = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
            .withLocale(Locale.US)
            .format(zoned) + " " + DateTimeFormatter.ofPattern("z", Locale.US).format(zoned)
        assertEquals(expectedLabel, LoadAlarmReceiver.formatPickupLabel(millis, zone, Locale.US))
        val pool = Executors.newFixedThreadPool(THREADS)
        try {
            val tasks = (0 until TASKS).map { i ->
                Callable { LoadAlarmReceiver.formatPickupLabel(millis + i * HOUR_MS, zone) }
            }
            val labels = pool.invokeAll(tasks).map { it.get() }
            val expected = (0 until TASKS).map { i -> LoadAlarmReceiver.formatPickupLabel(millis + i * HOUR_MS, zone) }
            assertEquals(expected, labels)
        } finally {
            pool.shutdown()
            pool.awaitTermination(5, TimeUnit.SECONDS)
        }
    }

    @Test
    fun noDuplicateCancellationCatchInOneTryChain() {
        val files = listOf(
            "com/truckerload/presentation/screens/camera/CameraViewModel.kt",
            "com/truckerload/presentation/screens/detail/LoadDetailViewModel.kt",
            "com/truckerload/presentation/screens/edit/EditLoadViewModel.kt",
            "com/truckerload/presentation/screens/scanner/ScannerViewModel.kt",
            "com/truckerload/presentation/utils/BusyGate.kt",
            "com/truckerload/utils/BackupService.kt",
        )
        files.forEach { path ->
            assertFalse("$path has an unreachable second CancellationException catch", hasDuplicate(readMainSource(path)))
        }
    }

    private fun hasDuplicate(source: String): Boolean {
        val lines = source.lines()
        val catchRx = Regex("""^(\s*)\} catch \(\w+: (?:kotlinx\.coroutines\.)?CancellationException\)""")
        return lines.indices.any { i ->
            val indent = catchRx.find(lines[i])?.groupValues?.get(1) ?: return@any false
            val chainEnd = (i + 1 until lines.size).firstOrNull { j ->
                lines[j].startsWith("$indent}") && !lines[j].startsWith("$indent} catch")
            } ?: lines.size
            (i + 1 until chainEnd).any { j -> lines[j].startsWith("$indent} catch") && catchRx.containsMatchIn(lines[j]) }
        }
    }

    private fun readMainSource(path: String): String {
        val candidates = listOf(
            java.io.File("src/main/java/$path"),
            java.io.File("app/src/main/java/$path"),
            java.io.File("truckerload/app/src/main/java/$path"),
        )
        return candidates.firstOrNull(java.io.File::isFile)?.readText()
            ?: error("Missing source $path")
    }

    private companion object {
        const val THREADS = 8
        const val TASKS = 64
        const val HOUR_MS = 3_600_000L
    }
}
