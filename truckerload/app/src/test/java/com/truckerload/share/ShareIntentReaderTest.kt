package com.truckerload.share

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ShareIntentReaderTest {

    @Test
    fun sendReadsTheStreamExtra() {
        val uri = Uri.parse("content://telegram/file/1")
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "fuel week")
        }
        val inbound = ShareIntentReader.read(intent)!!
        assertEquals(listOf(uri), inbound.streams)
        assertTrue(inbound.text.contains("fuel week"))
        assertEquals(ShareIntentReader.deliveryKey(intent), ShareIntentReader.deliveryKey(intent))
    }

    @Test
    fun sendMultipleReadsEveryStreamOnce() {
        val first = Uri.parse("content://telegram/file/1")
        val second = Uri.parse("content://telegram/file/2")
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "text/csv"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(first, second, first))
        }
        val inbound = ShareIntentReader.read(intent)!!
        assertEquals(listOf(first, second), inbound.streams)
    }

    @Test
    fun sendAlsoReadsClipDataWhenTheExtraIsMissing() {
        val uri = Uri.parse("content://downloads/fuel.xlsx")
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            clipData = ClipData.newRawUri("fuel.xlsx", uri)
        }
        assertEquals(listOf(uri), ShareIntentReader.read(intent)!!.streams)
    }

    @Test
    fun viewReadsTheDataUri() {
        val uri = Uri.parse("content://downloads/fuel.xlsx")
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.ms-excel")
        }
        val inbound = ShareIntentReader.read(intent)!!
        assertEquals(listOf(uri), inbound.streams)
        assertEquals("", inbound.text)
    }

    @Test
    fun viewIgnoresAWebLink() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/fuel.xlsx"))
        assertNull(ShareIntentReader.read(intent))
    }

    @Test
    fun aDifferentFileIsADifferentDelivery() {
        val first = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, Uri.parse("content://a/1"))
        }
        val second = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, Uri.parse("content://a/2"))
        }
        assertTrue(ShareIntentReader.deliveryKey(first) != ShareIntentReader.deliveryKey(second))
    }
}
