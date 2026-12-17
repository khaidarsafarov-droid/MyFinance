package com.truckerload.presentation.screens.settings

/**
 * One-shot request for what Settings should open on arrival. Profile's Backup row uses it to land
 * straight on the backup sheet instead of the Settings root (4#13).
 */
object SettingsLaunch {
    @Volatile
    private var pendingBackup = false

    fun requestBackup() {
        pendingBackup = true
    }

    internal fun takeInitialDetail(): SettingsDetail? {
        if (!pendingBackup) return null
        pendingBackup = false
        return SettingsDetail.DATA
    }
}
