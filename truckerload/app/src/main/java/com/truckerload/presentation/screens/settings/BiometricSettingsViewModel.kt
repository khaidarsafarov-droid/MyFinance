package com.truckerload.presentation.screens.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.preferences.BiometricUnlockStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class BiometricSettingsViewModel @Inject constructor(@ApplicationContext private val context: Context) : ViewModel() {

    private val gate = Mutex()
    private var store: BiometricUnlockStore? = null

    private val _enabled = MutableStateFlow<Boolean?>(null)
    val enabled: StateFlow<Boolean?> = _enabled.asStateFlow()

    init {
        viewModelScope.launch {
            _enabled.value = readEnabled()
        }
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val wrote = runCatching { withContext(Dispatchers.IO) { store().setEnabled(enabled) } }
            val error = wrote.exceptionOrNull()
            if (error is CancellationException) throw error
            if (wrote.isSuccess) _enabled.value = enabled
        }
    }

    private suspend fun readEnabled(): Boolean {
        val read = runCatching { withContext(Dispatchers.IO) { store().isEnabled() } }
        val error = read.exceptionOrNull()
        if (error is CancellationException) throw error
        return read.getOrDefault(false)
    }

    private suspend fun store(): BiometricUnlockStore {
        store?.let { return it }
        return withContext(Dispatchers.IO) {
            gate.withLock {
                store ?: BiometricUnlockStore(context).also { store = it }
            }
        }
    }
}
