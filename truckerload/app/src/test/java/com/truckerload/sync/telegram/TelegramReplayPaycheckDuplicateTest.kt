package com.truckerload.sync.telegram

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.truckerload.R
import com.truckerload.data.repository.DieselRepository
import com.truckerload.data.repository.LoadRepository
import com.truckerload.data.repository.PaycheckRepository
import com.truckerload.domain.model.Paycheck
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A duplicate paycheck replayed after pairing (chat known) gets the "Save anyway" offer. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelegramReplayPaycheckDuplicateTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val existing: Paycheck = mock()
    private val paychecks: PaycheckRepository = mock {
        onBlocking { getPaycheckForWeek(any(), any()) } doReturn existing
    }
    private val loads: LoadRepository = mock()
    private val diesel: DieselRepository = mock()
    private val settlement = """
        Driver: Alex Driver
        Week Start: 07/14/2026
        Week End: 07/20/2026
        Gross Pay: ${'$'}3,400.00
        Net Pay: ${'$'}2,750.25
    """.trimIndent()

    private fun pendingPrefs() =
        context.getSharedPreferences("telegram_replace_confirm", Context.MODE_PRIVATE)

    @Before
    fun setUp() {
        pendingPrefs().edit().clear().commit()
    }

    private fun process(chatId: String?): String = runBlocking {
        TelegramMessageParser(context).processMessage(
            text = settlement,
            messageDateSeconds = 1_784_000_000L,
            loadRepository = loads,
            paycheckRepository = paychecks,
            dieselRepository = diesel,
            prefs = context.getSharedPreferences("replay-test", Context.MODE_PRIVATE),
            chatId = chatId,
        )
    }

    @Test
    fun replayedDuplicatePaycheckStoresSaveAnywayOffer() {
        val reply = process("4242")
        assertEquals("", reply)
        val pending = PendingPaycheckStore(pendingPrefs()).load("4242")
        assertNotNull(pending)
        assertEquals(2750.25, pending!!.netAmount, 0.01)
    }

    @Test
    fun duplicatePaycheckWithoutChatKeepsTheOldTextReply() {
        val reply = process(null)
        assertNull(PendingPaycheckStore(pendingPrefs()).load("4242"))
        assertEquals(true, reply.isNotBlank())
        assertEquals(context.getString(R.string.sync_paycheck_exists, weekOfReply(reply)), reply)
    }

    private fun weekOfReply(reply: String): Int =
        Regex("\\d+").findAll(reply).map { it.value.toInt() }.firstOrNull { it in 1..53 } ?: -1
}
