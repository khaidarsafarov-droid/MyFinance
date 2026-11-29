package com.truckerload.domain.account

/** Shared rule for a driver's visible name (registration, first-run, and profile). */
object DisplayNameRules {
    fun isPresent(vararg parts: String): Boolean = parts.any { it.trim().isNotBlank() }
}
