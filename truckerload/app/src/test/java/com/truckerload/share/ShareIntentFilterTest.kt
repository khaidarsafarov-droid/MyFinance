package com.truckerload.share

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ShareIntentFilterTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun shareAndViewResolveEverySpreadsheetAndCsvType() {
        val mimes = listOf(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-excel",
            "text/csv",
            "text/comma-separated-values",
            "application/octet-stream",
        )
        listOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE, Intent.ACTION_VIEW).forEach { action ->
            mimes.forEach { mime ->
                assertTrue("$action $mime", resolves(action, mime))
            }
        }
    }

    @Test
    fun viewResolvesPdfBecauseRateConfirmationsAreImported() {
        assertTrue(resolves(Intent.ACTION_VIEW, "application/pdf"))
        assertTrue(resolves(Intent.ACTION_SEND, "application/pdf"))
        assertTrue(resolves(Intent.ACTION_SEND_MULTIPLE, "application/pdf"))
        assertTrue(resolves(Intent.ACTION_VIEW, "text/plain"))
        assertTrue(resolves(Intent.ACTION_VIEW, "image/jpeg"))
    }

    private fun resolves(action: String, mime: String): Boolean {
        val intent = Intent(action).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            if (action == Intent.ACTION_VIEW) {
                setDataAndType(Uri.parse("content://downloads/file"), mime)
            } else {
                type = mime
            }
        }
        return context.packageManager
            .queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .any { it.activityInfo.name == "com.truckerload.share.ShareReceiverActivity" }
    }
}
