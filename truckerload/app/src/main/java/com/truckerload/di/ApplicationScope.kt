package com.truckerload.di

import javax.inject.Qualifier

/**
 * Process-wide coroutine scope for work that must finish after a screen ViewModel is cleared.
 * Bound to [kotlinx.coroutines.Dispatchers.IO] in [ApplicationCoroutineModule].
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
