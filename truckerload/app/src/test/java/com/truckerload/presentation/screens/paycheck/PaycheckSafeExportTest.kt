package com.truckerload.presentation.screens.paycheck

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class PaycheckSafeExportTest {

    @Test
    fun successReturnsTrue() = runBlocking {
        assertTrue(safeExport("csv") { })
    }

    @Test
    fun ioOrShareFailureReturnsFalseInsteadOfCrashing() = runBlocking {
        assertFalse(safeExport("csv") { throw IOException("disk full") })
        assertFalse(safeExport("pdf") { throw android.content.ActivityNotFoundException("no share target") })
        assertFalse(safeExport("pdf") { throw SecurityException("revoked") })
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsNotSwallowed() {
        runBlocking { safeExport("csv") { throw CancellationException("left screen") } }
    }
}
