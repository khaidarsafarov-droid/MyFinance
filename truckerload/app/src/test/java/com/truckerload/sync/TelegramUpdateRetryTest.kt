package com.truckerload.sync

import android.content.Context
import com.truckerload.R
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.remote.TelegramUpdate
import com.truckerload.data.repository.DieselRepository
import com.truckerload.data.repository.LoadRepository
import com.truckerload.data.repository.PaycheckRepository
import com.truckerload.sync.telegram.TelegramApiClient
import com.truckerload.sync.telegram.TelegramHandledUpdateLedger
import com.truckerload.sync.telegram.TelegramMessageParser
import com.truckerload.sync.telegram.TelegramStateMachine
import com.truckerload.sync.telegram.TelegramUpdateDispatcher
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

/**
 * Infrastructure failures stay unhandled so [TelegramBotSyncEngine] can retry and then
 * dead-letter. A parse error is answered and marked handled on the first attempt.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelegramUpdateRetryTest {

    private lateinit var context: Context
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var apiClient: TelegramApiClient
    private lateinit var dispatcher: TelegramUpdateDispatcher
    private lateinit var engine: TelegramBotSyncEngine
    private val chatRestore: TelegramChatRestore = mock()

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        prefs = context.getSharedPreferences("retry-test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        runBlocking { SettingsDataStore(context).clearTelegramChatId() }
        runBlocking { SettingsDataStore(context).saveTelegramChatId(4242L) }
        apiClient = mock()
        dispatcher = TelegramUpdateDispatcher(context, apiClient, TelegramMessageParser(context))
        engine = TelegramBotSyncEngine(context)
    }

    @Test
    fun infrastructureFailureIsNotHandledUntilTheEngineDeadLettersIt() {
        runBlocking {
            chatRestore.stub {
                onBlocking { persistIncoming(any()) } doThrow IllegalStateException("offline", IOException("offline"))
            }
            val update = update(50L, "/help")
            val batch = TelegramBotSyncEngine.Batch(apiClient, prefs, SettingsDataStore(context))
            val handle = suspend { dispatch(update) }

            assertNull(engine.processUpdate(batch, update, handle))
            assertFalse(TelegramHandledUpdateLedger(prefs).isHandled(50L))

            assertNull(engine.processUpdate(batch, update, handle))
            val dead = engine.processUpdate(batch, update, handle)

            assertEquals(51L, dead)
            assertFalse(TelegramHandledUpdateLedger(prefs).isHandled(50L))
            verify(apiClient).sendMessage("4242", context.getString(R.string.sync_update_skipped_error))
            verify(apiClient, never()).sendWithMenu(eq("4242"), eq(context.getString(R.string.sync_parse_failed)))
        }
    }

    @Test
    fun parseErrorIsMarkedHandledImmediately() {
        runBlocking {
            chatRestore.stub {
                onBlocking { persistIncoming(any()) } doThrow IllegalArgumentException("bad rate")
            }
            val update = update(60L, "/help")
            val batch = TelegramBotSyncEngine.Batch(apiClient, prefs, SettingsDataStore(context))
            val next = engine.processUpdate(batch, update) { dispatch(update) }

            assertEquals(61L, next)
            assertTrue(TelegramHandledUpdateLedger(prefs).isHandled(60L))
            verify(apiClient).sendWithMenu("4242", context.getString(R.string.sync_parse_failed))
            verify(apiClient, never()).sendMessage(
                eq("4242"),
                eq(context.getString(R.string.sync_update_skipped_error)),
            )
        }
    }

    private suspend fun dispatch(update: TelegramUpdate) {
        dispatcher.handleUpdate(
            update = update,
            loadRepository = mock<LoadRepository>(),
            paycheckRepository = mock<PaycheckRepository>(),
            dieselRepository = mock<DieselRepository>(),
            chatRestore = chatRestore,
            prefs = prefs,
            stateMachine = TelegramStateMachine(prefs),
        )
    }

    private fun update(id: Long, body: String) = TelegramUpdate(
        updateId = id,
        chatId = "4242",
        chatType = "private",
        text = body,
    )
}
