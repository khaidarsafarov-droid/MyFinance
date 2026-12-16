package com.truckerload.presentation.screens.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.utils.BackupService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * "Create backup file" runs here, not in a composable scope, so turning the phone or swiping the
 * sheet away no longer kills the write halfway through the zip (5#9).
 */
@HiltViewModel
class ManualBackupViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    sealed interface Outcome {
        data object Failed : Outcome

        data class Saved(val result: BackupService.CreateResult) : Outcome
    }

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _outcome = MutableStateFlow<Outcome?>(null)
    val outcome: StateFlow<Outcome?> = _outcome.asStateFlow()

    fun create() {
        if (_busy.value) return
        _busy.value = true
        _outcome.value = null
        viewModelScope.launch {
            val result = BackupService.createManualBackup(appContext)
            _outcome.value = if (result == null) Outcome.Failed else Outcome.Saved(result)
            _busy.value = false
        }
    }

    fun consume() {
        _outcome.value = null
    }
}
