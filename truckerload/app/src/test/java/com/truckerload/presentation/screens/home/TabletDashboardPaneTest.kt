package com.truckerload.presentation.screens.home

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabletDashboardPaneTest {

    @Test
    fun splitJournalColumn_isNotWide() {
        // Landscape 1280 dp with the wide sidebar: the list pane is ~400 dp (GB-137 area 8 #1).
        assertFalse(tabletDashboardWide(sidebarWide = true, paneWidthDp = 406f))
        assertEquals(16.dp, tabletDashboardPadding(406f, 32.dp))
    }

    @Test
    fun fullWidthPane_staysWide() {
        assertTrue(tabletDashboardWide(sidebarWide = true, paneWidthDp = 968f))
        assertEquals(32.dp, tabletDashboardPadding(968f, 32.dp))
    }

    @Test
    fun noWideSidebar_neverWide() {
        assertFalse(tabletDashboardWide(sidebarWide = false, paneWidthDp = 1200f))
    }
}
