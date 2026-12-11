package com.truckerload.presentation.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.repository.account.AccountDeletionService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class DeleteAccountOutcome {
    Succeeded,
    Failed,
}

@HiltViewModel
class DeleteAccountViewModel @Inject constructor(private val deletion: AccountDeletionService) : ViewModel() {

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _outcome = MutableStateFlow<DeleteAccountOutcome?>(null)
    val outcome: StateFlow<DeleteAccountOutcome?> = _outcome.asStateFlow()

    fun deleteAccount() {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            _outcome.value = null
            try {
                val deleted = runCatching { deletion.deleteAccountAndSignOut() }
                val error = deleted.exceptionOrNull()
                if (error is CancellationException) throw error
                _outcome.value = if (deleted.isSuccess) {
                    DeleteAccountOutcome.Succeeded
                } else {
                    DeleteAccountOutcome.Failed
                }
            } finally {
                _busy.value = false
            }
        }
    }

    fun consumeOutcome() {
        _outcome.value = null
    }
}
