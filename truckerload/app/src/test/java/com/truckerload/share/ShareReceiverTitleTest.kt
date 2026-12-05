package com.truckerload.share

import com.truckerload.R
import org.junit.Assert.assertEquals
import org.junit.Test

class ShareReceiverTitleTest {

    @Test
    fun titlesMatchEachStatusIncludingNull() {
        assertEquals(R.string.share_import_rejected_title, shareReceiverTitleRes(ShareReceiverMessage.REJECTED))
        assertEquals(R.string.share_import_duplicate_title, shareReceiverTitleRes(ShareReceiverMessage.DUPLICATE))
        assertEquals(R.string.share_import_too_large_title, shareReceiverTitleRes(ShareReceiverMessage.TOO_LARGE))
        assertEquals(R.string.share_import_unreadable_title, shareReceiverTitleRes(ShareReceiverMessage.UNREADABLE))
        assertEquals(R.string.share_import_sign_in_title, shareReceiverTitleRes(ShareReceiverMessage.SIGN_IN))
        assertEquals(
            R.string.share_import_not_spreadsheet_title,
            shareReceiverTitleRes(ShareReceiverMessage.NOT_SPREADSHEET),
        )
        assertEquals(R.string.share_import_unreadable_title, shareReceiverTitleRes(null))
    }
}
