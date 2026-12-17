package com.truckerload.presentation.navigation

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.preferences.TelegramOnboardingStore
import com.truckerload.data.preferences.UserProfileStore
import com.truckerload.data.repository.account.RegistrationService
import com.truckerload.data.repository.social.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * First-run profile and Telegram-token gates that used to live in [NavGraph]
 * and read Auth / profile / registration through composition locals.
 */
@HiltViewModel
class OnboardingGateViewModel @Inject constructor(
    private val authStore: AuthStore,
    userProfileStore: UserProfileStore,
    private val profileRepository: ProfileRepository,
    private val registrationService: RegistrationService,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    val isLoggedIn: StateFlow<Boolean> = authStore.isLoggedIn

    private val _needsSetup = MutableStateFlow<Boolean?>(null)
    val needsSetup: StateFlow<Boolean?> = _needsSetup.asStateFlow()

    private val _needsTelegramOnboarding = MutableStateFlow<Boolean?>(null)
    val needsTelegramOnboarding: StateFlow<Boolean?> = _needsTelegramOnboarding.asStateFlow()

    init {
        viewModelScope.launch {
            combine(authStore.isLoggedIn, userProfileStore.setupComplete) { loggedIn, setupComplete ->
                loggedIn to setupComplete
            }.collect { (loggedIn, setupComplete) ->
                refresh(loggedIn, setupComplete)
            }
        }
    }

    fun onSetupCompleted() {
        _needsSetup.value = false
        viewModelScope.launch { _needsTelegramOnboarding.value = telegramShouldPrompt() }
    }

    fun onTelegramOnboardingFinished() {
        _needsTelegramOnboarding.value = false
    }

    private suspend fun refresh(loggedIn: Boolean, setupComplete: Boolean) {
        if (!loggedIn) {
            _needsSetup.value = null
            _needsTelegramOnboarding.value = null
            return
        }
        if (setupComplete) {
            _needsSetup.value = false
            _needsTelegramOnboarding.value = telegramShouldPrompt()
            // Identity sync is not needed to decide the gate; keep it off the first frame.
            viewModelScope.launch(Dispatchers.IO) {
                profileRepository.syncIdentityFromUserProfile()
            }
            return
        }
        withContext(Dispatchers.IO) {
            profileRepository.syncIdentityFromUserProfile()
            profileRepository.maybeMarkSetupCompleteFromExistingProfile()
        }
        val needsSetup = registrationService.needsRequiredOnboarding() ||
            profileRepository.needsProfileSetup()
        if (needsSetup) {
            // GB-137 area 3 #17: profiles from the old sign-up flow are finished silently (iOS has no such screen).
            withContext(Dispatchers.IO) { runCatching { registrationService.completeLegacySilently() } }
        }
        _needsSetup.value = false
        _needsTelegramOnboarding.value = telegramShouldPrompt()
    }

    /** GB-137 area 3 #12: SecurePreferences off the main thread, keyed by the signed-in user id flow. */
    private suspend fun telegramShouldPrompt(): Boolean = withContext(Dispatchers.IO) {
        val userId = authStore.userId.value ?: authStore.currentUserIdOrNull()
        TelegramOnboardingStore(appContext, userId).shouldPrompt(appContext)
    }
}
