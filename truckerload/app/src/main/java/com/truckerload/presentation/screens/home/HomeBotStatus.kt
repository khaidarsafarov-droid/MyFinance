package com.truckerload.presentation.screens.home

import android.app.Application
import com.truckerload.data.preferences.TelegramTokenStore
import com.truckerload.data.premium.PremiumAccess
import com.truckerload.data.remote.TelegramBotHealth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Whether the Telegram bot can answer: Premium on, token set and accepted by Telegram.
 * Drives the Home status dot, so a locked bot never shows a lit dot.
 */
internal class HomeBotStatus(private val app: Application) {

    enum class State { NOT_CONFIGURED, ACTIVE, INACTIVE }

    suspend fun check(): State = if (!premiumUnlocked()) {
        State.INACTIVE
    } else {
        // Token reads hit the keystore and disk. Keep them off the main thread.
        withContext(Dispatchers.IO) {
            val store = TelegramTokenStore(app)
            when {
                !store.hasToken() -> State.NOT_CONFIGURED
                TelegramBotHealth.check(store.getToken()).ok -> State.ACTIVE
                else -> State.INACTIVE
            }
        }
    }

    /** Replaced in tests; the real answer is the Play subscription state. */
    internal var premiumUnlocked: () -> Boolean = { PremiumAccess.get(app).isUnlocked() }
}
