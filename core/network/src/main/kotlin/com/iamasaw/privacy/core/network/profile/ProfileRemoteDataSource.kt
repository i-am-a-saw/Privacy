package com.iamasaw.privacy.core.network.profile

import com.iamasaw.privacy.core.network.dto.ProfileDto

/** Defines the server operations for creating and looking up user profiles. */
interface ProfileRemoteDataSource {
    /**
     * Creates the signed-in account's profile with [username], [displayName], and [avatarPath].
     * Returns the saved profile.
     */
    suspend fun createProfile(
        username: String,
        displayName: String?,
        avatarPath: String? = null,
    ): ProfileDto

    /** Looks up an exact [username] and returns null when there is no matching profile. */
    suspend fun findByUsername(username: String): ProfileDto?

    /** Fetches the signed-in account's profile, or returns null when that account has no profile yet. */
    suspend fun fetchOwnProfile(): ProfileDto?
}
