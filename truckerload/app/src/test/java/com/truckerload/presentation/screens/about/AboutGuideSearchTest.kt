package com.truckerload.presentation.screens.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class AboutGuideSearchTest {

    private val sections = listOf(
        "1. Loads" to "Add a load with broker, rate and miles.",
        "3. Dispute" to "Mark a load as disputed and track the amount.",
        "14. Backup" to "Create a backup file and restore it on a new phone.",
        "7. Налоги" to "Квартальный налог и вычеты.",
    )

    @Test
    fun blankQuery_showsEverySection() {
        assertEquals(listOf(0, 1, 2, 3), AboutGuideSearch.visibleIndexes(sections, "  ", Locale.US))
    }

    @Test
    fun query_matchesTitleOrBodyIgnoringCase() {
        assertEquals(listOf(1), AboutGuideSearch.visibleIndexes(sections, "DISPUTE", Locale.US))
        assertEquals(listOf(2), AboutGuideSearch.visibleIndexes(sections, "restore", Locale.US))
    }

    @Test
    fun everyWordMustMatch() {
        assertEquals(listOf(0, 1), AboutGuideSearch.visibleIndexes(sections, "load", Locale.US))
        assertEquals(listOf(1), AboutGuideSearch.visibleIndexes(sections, "load amount", Locale.US))
        assertTrue(AboutGuideSearch.visibleIndexes(sections, "load fuel", Locale.US).isEmpty())
    }

    @Test
    fun cyrillicQueryWorks() {
        assertEquals(listOf(3), AboutGuideSearch.visibleIndexes(sections, "НАЛОГ", Locale.forLanguageTag("ru")))
    }

    @Test
    fun sectionsOpenWhileSearchingAndOtherwiseOnlyWhenTapped() {
        assertTrue(AboutGuideSearch.isExpanded(5, "tax", emptySet()))
        assertFalse(AboutGuideSearch.isExpanded(5, "", setOf(1)))
        assertTrue(AboutGuideSearch.isExpanded(1, "", setOf(1)))
    }

    @Test
    fun guideKeepsFifteenSections() {
        assertEquals(15, AboutGuideSections.size)
    }
}
