package com.truckerload.presentation.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.truckerload.domain.model.Load
import com.truckerload.presentation.components.LoadCardModel
import com.truckerload.presentation.components.SwipeableLoadCard
import com.truckerload.presentation.motion.arriveIfRecent
import com.truckerload.presentation.utils.adaptiveHorizontalPadding

/** Flat list rows for multi-column home journal (headers full-width, loads chunked). */
sealed class HomeGridRow {
    data class FullWidth(val item: HomeListItem) : HomeGridRow()
    data class Loads(val loads: List<Load>) : HomeGridRow()
}

/**
 * Groups consecutive [HomeListItem.LoadItem]s into rows of [columns]; headers stay full-width.
 */
fun buildHomeGridRows(items: List<HomeListItem>, columns: Int): List<HomeGridRow> {
    require(columns >= 1)
    if (columns == 1) {
        return items.map { item ->
            when (item) {
                is HomeListItem.LoadItem -> HomeGridRow.Loads(listOf(item.load))
                else -> HomeGridRow.FullWidth(item)
            }
        }
    }
    val rows = mutableListOf<HomeGridRow>()
    val pending = mutableListOf<Load>()
    fun flush() {
        if (pending.isEmpty()) return
        rows += HomeGridRow.Loads(pending.toList())
        pending.clear()
    }
    for (item in items) {
        when (item) {
            is HomeListItem.LoadItem -> {
                pending += item.load
                if (pending.size >= columns) flush()
            }

            is HomeListItem.FilteredSectionHeader -> Unit

            else -> {
                flush()
                rows += HomeGridRow.FullWidth(item)
            }
        }
    }
    flush()
    return rows
}

/** Number of LazyColumn rows for a paged load list at [columns] per row. */
fun pagedLoadRowCount(itemCount: Int, columns: Int): Int {
    if (itemCount <= 0) return 0
    val cols = columns.coerceAtLeast(1)
    return (itemCount + cols - 1) / cols
}

/**
 * Key a paged grid row by load ids once every item in the row has loaded.
 * Placeholder rows keep a stable index key so LazyColumn does not jump
 * when a mid-fling peek flips from null to an id.
 */
fun pagedLoadRowKey(rowIndex: Int, columns: Int, itemCount: Int, peekId: (itemIndex: Int) -> String?): String {
    val cols = columns.coerceAtLeast(1)
    val start = rowIndex * cols
    val end = minOf(start + cols, itemCount)
    if (start >= end) return "page_row_$rowIndex"
    val ids = (start until end).map { peekId(it) }
    return if (ids.isNotEmpty() && ids.all { it != null }) {
        "loads_${ids.joinToString("_")}"
    } else {
        "page_row_$rowIndex"
    }
}

@Composable
internal fun HomeLoadCardRow(
    cards: List<LoadCardModel>,
    columns: Int,
    settleKey: Any,
    onLoadClick: (String) -> Unit,
    onDelete: (id: String, tripId: String) -> Unit,
    onLoadCamera: (loadId: String, tripId: String, loadDate: String) -> Unit,
    onLoadScan: (loadId: String, tripId: String, loadDate: String) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val horizontal = adaptiveHorizontalPadding()
    val enableSwipe = columns == 1
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontal),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        cards.forEach { card ->
            SwipeableLoadCard(
                card = card,
                onClick = { if (card.id.isNotBlank()) onLoadClick(card.id) },
                onDelete = { if (card.id.isNotBlank()) onDelete(card.id, card.tripId) },
                modifier = Modifier
                    .weight(1f)
                    .arriveIfRecent(card.parsedAt),
                onCameraClick = {
                    if (card.id.isNotBlank()) {
                        onLoadCamera(card.id, card.tripId, card.date)
                    }
                },
                onScanClick = {
                    if (card.id.isNotBlank()) {
                        onLoadScan(card.id, card.tripId, card.date)
                    }
                },
                settleKey = settleKey,
                enableSwipe = enableSwipe,
                compact = compact,
            )
        }
        repeat(columns - cards.size) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}
