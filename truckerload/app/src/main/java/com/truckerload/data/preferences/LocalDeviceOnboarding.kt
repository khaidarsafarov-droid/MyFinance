@file:Suppress("ktlint")

package com.truckerload.data.preferences

import com.truckerload.domain.account.DisplayNameRules

/**
 * First-launch local identity. Name is optional — skip and fill it later
 * (profile, or before sharing a My numbers file).
 * Room and prefs stay keyed by [AccountIds.LOCAL_DEV] on this device.
 */
object LocalDeviceOnboarding {
    const val LOCAL_EMAIL = "local@truckerload.local"

    /** Either given name or family name is enough. */
    fun namesAreValid(givenName: String, familyName: String = ""): Boolean =
        DisplayNameRules.isPresent(givenName, familyName)

    fun complete(
        authStore: AuthStore,
        userProfileStore: UserProfileStore,
        givenName: String = "",
        familyName: String = "",
    ) {
        val given = givenName.trim()
        val family = familyName.trim()
        val named = given.isNotBlank() || family.isNotBlank()
        AuthLogin.completeLogin(
            authStore = authStore,
            userProfileStore = userProfileStore,
            userId = AccountIds.LOCAL_DEV,
            profile = UserProfile(
                email = LOCAL_EMAIL,
                givenName = given,
                familyName = family,
                photoUrl = null,
                customDisplayName = named,
            ),
            rememberMe = true,
            provider = AuthProvider.LOCAL,
        )
        userProfileStore.setSetupComplete(true)
    }
}
