package com.truckerload.presentation.screens.scanner

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanLaunchPolicyTest {

    @Test
    fun initialLaunchWhenNothingIsPending() {
        assertTrue(shouldLaunchDocumentScanner(request(key = 0, flag = false, pending = false)))
    }

    @Test
    fun pendingResultBlocksTheAutomaticLaunch() {
        assertFalse(shouldLaunchDocumentScanner(request(key = 0, flag = false, pending = true)))
    }

    @Test
    fun addAnotherLaunchesWhileAResultIsOnScreen() {
        assertTrue(shouldLaunchDocumentScanner(request(key = 2, flag = true, pending = true)))
    }

    @Test
    fun addAnotherWaitsUntilTheLaunchFlagIsSet() {
        assertFalse(shouldLaunchDocumentScanner(request(key = 2, flag = false, pending = true)))
    }

    @Test
    fun processingBlocksAnotherLaunch() {
        assertFalse(
            shouldLaunchDocumentScanner(
                request(key = 1, flag = true, pending = true, processing = true),
            ),
        )
    }

    private fun request(key: Int, flag: Boolean, pending: Boolean, processing: Boolean = false, done: Boolean = false) =
        ScannerLaunchRequest(
            scanLaunchKey = key,
            launchScannerPending = flag,
            hasPendingScan = pending,
            isProcessing = processing,
            autoAttachedAndDone = done,
        )
}
