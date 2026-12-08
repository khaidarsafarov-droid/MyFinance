package com.truckerload.presentation.screens.auth

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.preferences.TelegramOnboardingStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Owns the first-run bot wizard's disk access.
 *
 * The screen subscribes to [userId] and never calls [AuthStore.currentUserIdOrNull] during
 * composition. That call returns null while auth is still loading and would open the unscoped
 * `telegram_onboarding_enc` file instead of the account file.
 */
@HiltViewModel
class TelegramOnboardingViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val authStore: AuthStore,
    private val settings: SettingsDataStore,
) : ViewModel() {

    val userId: StateFlow<String?> = authStore.userId

    val pairedChatId: StateFlow<Long?> = authStore.userId
        .flatMapLatest { id -> chatId(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun markCompleted() {
        viewModelScope.launch(Dispatchers.IO) {
            val id = authStore.userId.value?.takeIf { it.isNotBlank() }
                ?: authStore.userId.first { !it.isNullOrBlank() }.orEmpty()
            if (id.isBlank()) return@launch
            TelegramOnboardingStore(appContext, id).markCompleted()
        }
    }

    private fun chatId(id: String?): Flow<Long?> = if (id.isNullOrBlank()) {
        flowOf(null)
    } else {
        settings.observeTelegramChatId()
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
