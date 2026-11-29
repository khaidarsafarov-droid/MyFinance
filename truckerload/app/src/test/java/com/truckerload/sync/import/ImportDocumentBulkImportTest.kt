package com.truckerload.sync.import

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportDocumentBulkImportTest {

    @Test
    fun csvIsAcceptedOnlyDuringActiveImportSession() {
        assertFalse(
            ImportDocumentHandler.isBulkImport("loads.csv", "text/csv", sessionActive = false),
        )
        assertTrue(
            ImportDocumentHandler.isBulkImport("loads.csv", "text/csv", sessionActive = true),
        )
        assertTrue(
            ImportDocumentHandler.isBulkImport(
                "loads.csv",
                "application/octet-stream",
                sessionActive = true,
            ),
        )
        assertTrue(
            ImportDocumentHandler.isSupportedCsv("week.csv", "text/comma-separated-values"),
        )
    }

    @Test
    fun telegramHtmlExportIsAcceptedWithoutASession() {
        assertTrue(
            ImportDocumentHandler.isBulkImport("messages.html", "text/html", sessionActive = false),
        )
    }
}
