package com.truckerload.sync.telegram

import com.truckerload.domain.ingest.ReceiptPreview

/** What [TelegramReceiptConfirmStore.lookup] found for one chat. */
internal sealed class ReceiptDraftLookup {
    data class Ready(val preview: ReceiptPreview) : ReceiptDraftLookup()

    /** The saved draft was older than the store TTL. The row is already removed. */
    data class Expired(val savedAtMillis: Long) : ReceiptDraftLookup()

    /** Nothing is waiting: never saved, already confirmed, or already reported expired. */
    data object Missing : ReceiptDraftLookup()
}
