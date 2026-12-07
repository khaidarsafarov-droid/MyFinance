package com.truckerload.sync.telegram

import android.content.Context
import android.content.SharedPreferences
import com.truckerload.R
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.remote.TelegramUpdate
import com.truckerload.data.repository.DieselRepository
import com.truckerload.data.repository.LoadRepository
import com.truckerload.data.repository.PaycheckRepository
import com.truckerload.domain.ingest.ReceiptKind
import com.truckerload.domain.ingest.ReceiptPreview
import com.truckerload.domain.parser.LoadDraftFields
import com.truckerload.domain.parser.MessageParseService
import com.truckerload.sync.TelegramChatRestore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The chat in the Dec 7 screenshot: a rate con was reviewed, then the same trip was
 * updated, then "draft expired" arrived five times. Extra sync passes and extra taps
 * must not repeat that line, and a load review is not a receipt.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelegramReceiptExpiredSpamTest {

    private lateinit var context: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var apiClient: TelegramApiClient
    private lateinit var dispatcher: TelegramUpdateDispatcher
    private val chatRestore: TelegramChatRestore = mock()
    private val loads: LoadRepository = mock()
    private val paychecks: PaycheckRepository = mock()
    private val diesel: DieselRepository = mock()

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        prefs = context.getSharedPreferences("receipt-expired-spam", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        runBlocking { SettingsDataStore(context).clearTelegramChatId() }
        runBlocking { SettingsDataStore(context).saveTelegramChatId(CHAT_ID) }
        apiClient = mock()
        dispatcher = TelegramUpdateDispatcher(context, apiClient, TelegramMessageParser(context))
    }

    @Test
    fun sameRateConUpdateIsReviewedOnceAndDoesNotSaveOrExpire() {
        val update = text(UPDATE_ID, NEEDS_REVIEW)
        repeat(PASSES) { send(update) }
        runBlocking {
            verify(apiClient, times(1)).sendHtml(eq(CHAT), any(), anyOrNull())
            verify(apiClient, never()).sendWithMenu(any(), eq(expired()))
        }
        verifyNoInteractions(loads)
    }

    @Test
    fun repeatedYesOnAFinishedLoadReviewDoesNotSendReceiptExpired() = runBlocking {
        TelegramIncompleteLoadStore(prefs).save(
            CHAT,
            LoadDraftFields(tripId = "T-11288KRRB", rate = "3124.26", miles = "1014.85"),
            RATE_CON,
            messageDateSeconds = null,
        )
        var saves = 0
        val handler = TelegramLoadOutcomeHandler(
            context = context,
            apiClient = apiClient,
            parseService = MessageParseService(),
            saveLoads = { _, _, _, _, _ -> saves += 1 },
            askConfirmation = { _, _, _ -> },
        )
        repeat(PASSES) {
            handler.handleLoadReviewCallback(TelegramReceiptKeyboard.REVIEW_YES, CHAT, loads, prefs)
        }
        assertEquals(1, saves)
        verify(apiClient, never()).sendWithMenu(any(), eq(expired()))
    }

    @Test
    fun tapsAfterTheLoadReviewDraftIsGoneStayQuiet() {
        repeat(PASSES) { index ->
            send(callback(updateId = 20L + index, data = TelegramReceiptKeyboard.REVIEW_YES))
        }
        runBlocking {
            verify(apiClient, times(PASSES)).answerCallbackQuery(any(), eq("OK"))
            verify(apiClient, never()).sendWithMenu(any(), eq(expired()))
        }
    }

    @Test
    fun oneExpiredReceiptDraftIsAnnouncedOnceAcrossSyncPasses() {
        val store = TelegramReceiptConfirmStore(prefs, context)
        store.save(CHAT, paycheckDraft())
        store.expireDraft(CHAT)
        repeat(PASSES) { index ->
            send(callback(updateId = 40L + index, data = TelegramReceiptKeyboard.CONFIRM))
        }
        send(callback(updateId = 40L, data = TelegramReceiptKeyboard.CONFIRM))
        runBlocking {
            verify(apiClient, times(1)).sendWithMenu(CHAT, expired())
        }
    }

    private fun send(update: TelegramUpdate) = runBlocking {
        dispatcher.handleUpdate(
            update,
            loads,
            paychecks,
            diesel,
            chatRestore,
            prefs,
            TelegramStateMachine(prefs),
        )
    }

    private fun expired(): String = context.getString(R.string.sync_receipt_expired)

    private fun text(updateId: Long, body: String) = TelegramUpdate(
        updateId = updateId,
        chatId = CHAT,
        chatType = "private",
        text = body,
    )

    private fun callback(updateId: Long, data: String) = TelegramUpdate(
        updateId = updateId,
        chatId = CHAT,
        chatType = "private",
        text = data,
        callbackQueryId = "cb-$updateId",
        isCallbackQuery = true,
    )

    private fun paycheckDraft() = ReceiptPreview(
        kind = ReceiptKind.PAYCHECK,
        amount = 100.0,
        gallons = null,
        pricePerGallon = null,
        date = null,
        location = null,
        vendor = null,
        driverName = null,
        tripId = null,
        extractedText = "Net Pay 100.00",
        highlightToken = "100.00",
    )

    private companion object {
        const val CHAT_ID = 4242L
        const val CHAT = "4242"
        const val UPDATE_ID = 7L
        const val PASSES = 5
        val NEEDS_REVIEW = """
            Trip ID: T-99887766
            Total Rate: ${'$'}100.00
            Total Loaded Miles: 2000
            Pu-address: Chicago, IL 60601
            Del-address: Los Angeles, CA 90001
        """.trimIndent()
        val RATE_CON = """
            Trip ID: T-11288KRRB
            Total Rate: 3124.26
            Total Loaded Miles: 1014.85
            Pu-address: Shoemakersville, PA
            Del-address: Ocala, FL
        """.trimIndent()
    }
}
