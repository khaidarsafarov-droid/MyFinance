package com.truckerload.domain.parser

import com.truckerload.domain.importing.XlsxWorkbookReader
import com.truckerload.domain.ingest.DocumentBytesDecoder
import com.truckerload.utils.PdfTextLayerExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResilientParserTest {

    @Test
    fun binaryGarbageIsRejectedWithoutCrashing() {
        val garbage = ByteArray(4096) { (it % 31).toByte() }.toString(Charsets.ISO_8859_1)
        val outcome = LoadParsingEngine.parseDetailed(ParseInput.PlainText(garbage))
        assertTrue(outcome is ParseOutcome.Rejected)
        assertEquals(
            ParseInputSanitizer.RejectReason.BINARY_GARBAGE,
            (outcome as ParseOutcome.Rejected).reason,
        )
        val parsed = LoadParsingEngine.parse(ParseInput.PlainText(garbage))
        assertTrue(parsed.isSuccess)
    }

    @Test
    fun emptyAndWhitespaceInputIsRejected() {
        val outcome = LoadParsingEngine.parseDetailed(ParseInput.PlainText("   \n\t  "))
        assertTrue(outcome is ParseOutcome.Rejected)
        assertEquals(
            ParseInputSanitizer.RejectReason.EMPTY_OR_BLANK,
            (outcome as ParseOutcome.Rejected).reason,
        )
    }

    @Test
    fun hugeRandomTextDoesNotHang() {
        val huge = "Random chat noise 12345 ".repeat(50_000)
        val start = System.currentTimeMillis()
        val outcome = LoadParsingEngine.parseDetailed(ParseInput.PlainText(huge))
        val elapsed = System.currentTimeMillis() - start
        assertTrue(outcome is ParseOutcome.Unrecognized)
        assertTrue("Too slow: ${elapsed}ms", elapsed < 5_000)
    }

    @Test
    fun partialLoadWithoutRateIsIncompleteWithPrefill() {
        val text = "Trip ID: T-12345678\nPu-address: Dallas, TX\nDel-address: Atlanta, GA"
        val outcome = LoadParsingEngine.parseDetailed(ParseInput.PlainText(text))
        assertTrue(outcome is ParseOutcome.Incomplete)
        val inc = outcome as ParseOutcome.Incomplete
        assertTrue(LoadField.RATE in inc.completeness.missingRequired)
        assertEquals("T-12345678", inc.draft.tripId)
    }

    @Test
    fun absurdRpmTriggersNeedsReview() {
        val text = """
            Trip ID: T-99887766
            Total Rate: $100.00
            Total Loaded Miles: 2000
            Pu-address: Chicago, IL 60601
            Del-address: Los Angeles, CA 90001
        """.trimIndent()
        val outcome = LoadParsingEngine.parseDetailed(ParseInput.PlainText(text))
        assertTrue(outcome is ParseOutcome.NeedsReview)
        val review = (outcome as ParseOutcome.NeedsReview).review
        assertTrue(ReviewFlag.RPM_LOW in review.flags)
    }

    @Test
    fun validRelayLoadIsReadyAndMatchesParse() {
        val text = """
            Trip ID: T-11223344
            Total Rate: $1,850.00
            Total Loaded Miles: 620
            PU# 1
            Pu-address: Newark, NJ 07102
            Del-address: Columbus, OH 43215
        """.trimIndent()
        val input = ParseInput.PlainText(text)
        val outcome = LoadParsingEngine.parseDetailed(input)
        assertTrue(outcome is ParseOutcome.Ready)
        val ready = outcome as ParseOutcome.Ready
        val parsed = LoadParsingEngine.parse(input)
        assertTrue(parsed.isSuccess)
        assertEquals(parsed.getOrThrow(), ready.loads)
    }

    @Test
    fun brokenZipAndPdfDoNotThrow() {
        val brokenZip = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x00, 0x01, 0x02, 0x03)
        assertNull(
            DocumentBytesDecoder.decode(
                brokenZip,
                "rate.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            ),
        )
        assertTrue(XlsxWorkbookReader.readAllSheets(brokenZip).isEmpty())
        val brokenPdf = "%PDF-1.4 not a real pdf".toByteArray()
        assertEquals("", PdfTextLayerExtractor.extract(brokenPdf))
        assertFalse(ParseInputSanitizer.rejectIfTooLarge(ParseInputSanitizer.MAX_DOCUMENT_BYTES))
        assertTrue(ParseInputSanitizer.rejectIfTooLarge(ParseInputSanitizer.MAX_DOCUMENT_BYTES + 1))
    }
}
