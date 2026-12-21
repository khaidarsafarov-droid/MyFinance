package com.truckerload.share

import androidx.test.core.app.ApplicationProvider
import com.truckerload.domain.share.InboundKind
import com.truckerload.domain.share.SharedFileFormat
import com.truckerload.domain.share.SmartFileConfidence
import com.truckerload.domain.share.SmartFileQuota
import com.truckerload.domain.share.SmartFileVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SharePendingStoreTest {

    @Test
    fun pendingFileSurvivesUntilTwentyFourHoursThenExpires() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        var now = 5_000_000L
        val store = SharePendingStore(context) { now }
        val file = ShareKeptFile(
            path = "/cache/share-inbox/kept/rate.pdf",
            displayName = "rate.pdf",
            mime = "application/pdf",
            format = SharedFileFormat.PDF,
            text = "Rate confirmation",
        )
        val verdict = SmartFileVerdict(InboundKind.LOAD, SmartFileConfidence.HIGH)
        store.save(listOf(file), verdict, autoFillArmed = true)
        assertNotNull(store.load())
        assertEquals("rate.pdf", store.load()?.files?.single()?.displayName)
        now += SmartFileQuota.PENDING_TTL_MS
        assertNotNull(store.load())
        now += 1
        assertNull(store.load())
    }
}
