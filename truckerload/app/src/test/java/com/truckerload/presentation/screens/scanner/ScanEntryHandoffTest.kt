package com.truckerload.presentation.screens.scanner

import com.truckerload.domain.model.ScanDocumentCategory
import com.truckerload.domain.share.ShareImportDestination
import com.truckerload.presentation.navigation.Routes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScanEntryHandoffTest {
    @Test
    fun loadDieselAndPaycheckScansOpenTheirAddScreens() {
        assertEquals(Routes.ADD_LOAD, ScanEntryHandoff.target(ScanDocumentCategory.LOAD)?.route)
        assertEquals(ShareImportDestination.ADD_LOAD, ScanEntryHandoff.target(ScanDocumentCategory.LOAD)?.destination)
        assertEquals(Routes.ADD_DIESEL, ScanEntryHandoff.target(ScanDocumentCategory.DIESEL)?.route)
        assertEquals(
            ShareImportDestination.DIESEL_RECEIPT,
            ScanEntryHandoff.target(ScanDocumentCategory.DIESEL)?.destination,
        )
        assertEquals(Routes.ADD_PAYCHECK, ScanEntryHandoff.target(ScanDocumentCategory.PAYCHECK)?.route)
    }

    @Test
    fun otherCategoriesStayDocumentsOnly() {
        ScanDocumentCategory.entries
            .filter { it !in setOf(ScanDocumentCategory.LOAD, ScanDocumentCategory.DIESEL, ScanDocumentCategory.PAYCHECK) }
            .forEach { assertNull(it.name, ScanEntryHandoff.target(it)) }
    }
}
