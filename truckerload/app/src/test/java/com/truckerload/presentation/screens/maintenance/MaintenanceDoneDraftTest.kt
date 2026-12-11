package com.truckerload.presentation.screens.maintenance

import org.junit.Assert.assertEquals
import org.junit.Test

/** Done sheet: a typed cost is kept as the first line even when line items are entered (same as iOS). */
class MaintenanceDoneDraftTest {

    @Test
    fun costAndLineItems_costBecomesFirstLine_andTotalIsSum() {
        val draft = DoneDraft(
            taskId = 1,
            title = "Oil change",
            date = "2026-12-11",
            cost = "120.50",
            lines = listOf(ArchiveLineDraft("Filter", "30"), ArchiveLineDraft("Labor", "49.50")),
        )
        val rows = draft.toEntries(now = 5L, metric = false)
        assertEquals(listOf("Oil change", "Filter", "Labor"), rows.map { it.description })
        assertEquals(listOf(12_050L, 3_000L, 4_950L), rows.map { it.amount.cents })
        assertEquals(20_000L, draft.totalMoney().cents)
        assertEquals(rows.sumOf { it.amount.cents }, draft.totalMoney().cents)
    }

    @Test
    fun lineItemsWithoutCost_keepOnlyTheItems() {
        val draft = DoneDraft(taskId = 1, title = "Oil change", lines = listOf(ArchiveLineDraft("Filter", "30")))
        assertEquals(listOf("Filter"), draft.toEntries(now = 5L, metric = false).map { it.description })
        assertEquals(3_000L, draft.totalMoney().cents)
    }

    @Test
    fun costOnly_oneRowNamedAfterTheReminder() {
        val draft = DoneDraft(taskId = 1, title = "Oil change", cost = "80")
        val rows = draft.toEntries(now = 5L, metric = false)
        assertEquals(1, rows.size)
        assertEquals("Oil change", rows.single().description)
        assertEquals(8_000L, rows.single().amount.cents)
    }
}
