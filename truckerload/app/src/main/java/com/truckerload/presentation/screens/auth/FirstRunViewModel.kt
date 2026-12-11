package com.truckerload.presentation.screens.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.R
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.preferences.LocalDeviceOnboarding
import com.truckerload.data.preferences.UserProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class FirstRunUiState(
    val givenName: String = "",
    val familyName: String = "",
    val isSaving: Boolean = false,
    val savingSkip: Boolean = false,
    val errorMessageRes: Int? = null,
)

@HiltViewModel
class FirstRunViewModel @Inject constructor(auth: AuthStore, profile: UserProfileStore) : ViewModel() {
    private val authStore = auth
    private val userProfileStore = profile

    private val _uiState = MutableStateFlow(FirstRunUiState())
    val uiState: StateFlow<FirstRunUiState> = _uiState.asStateFlow()

    fun onGivenNameChanged(value: String) {
        _uiState.update { it.copy(givenName = value, errorMessageRes = null) }
    }

    fun onFamilyNameChanged(value: String) {
        _uiState.update { it.copy(familyName = value, errorMessageRes = null) }
    }

    fun onSave() {
        val state = _uiState.value
        if (state.isSaving) return
        if (!LocalDeviceOnboarding.namesAreValid(state.givenName, state.familyName)) {
            _uiState.update { it.copy(errorMessageRes = R.string.first_run_name_required) }
            return
        }
        finish(state.givenName, state.familyName, skip = false)
    }

    fun onSkip() {
        val state = _uiState.value
        if (state.isSaving) return
        finish(givenName = "", familyName = "", skip = true)
    }

    private fun finish(givenName: String, familyName: String, skip: Boolean) {
        _uiState.update { it.copy(isSaving = true, savingSkip = skip, errorMessageRes = null) }
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    LocalDeviceOnboarding.complete(
                        authStore = authStore,
                        userProfileStore = userProfileStore,
                        givenName = givenName,
                        familyName = familyName,
                    )
                }.isSuccess
            }
            if (!saved) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        savingSkip = false,
                        errorMessageRes = R.string.common_save_failed,
                    )
                }
            }
        }
    }
}
