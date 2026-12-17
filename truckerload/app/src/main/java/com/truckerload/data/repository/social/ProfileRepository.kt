package com.truckerload.data.repository.social

import com.truckerload.domain.social.DriverProfile
import com.truckerload.domain.social.EnhancedDriverProfile
import com.truckerload.domain.social.SocialResult
import kotlinx.coroutines.flow.Flow

interface ProfileRepository {
    suspend fun syncIdentityFromUserProfile()
    suspend fun needsProfileSetup(): Boolean
    suspend fun maybeMarkSetupCompleteFromExistingProfile()
    suspend fun completeProfileSetup(
        displayName: String,
        phoneNumber: String,
        homeCountryIso2: String,
        truckType: String = "",
        dateOfBirthEpochDay: Long? = null,
        licenseClass: String = "",
        cdlNumber: String = "",
        axleCount: Int = 0,
        homeHubCity: String = "",
    ): SocialResult<Unit>
    suspend fun updateOwnName(givenName: String, familyName: String)
    suspend fun clearLocalIdentity()
    fun watchMyEnhancedProfile(): Flow<EnhancedDriverProfile>
    fun watchMyProfile(): Flow<DriverProfile>

    /** Home state as a US state / DC code, blank to clear (GB-137 area 4 #3). */
    suspend fun updateHomeState(code: String) {}

    /** One-time cleanup: keep a valid US state / DC code, clear old country codes and junk. */
    suspend fun migrateHomeState() {}
}
