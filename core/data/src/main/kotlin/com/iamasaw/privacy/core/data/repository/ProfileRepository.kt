package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.model.User

/** Creates the signed-in user's profile and looks up profiles by username. */
interface ProfileRepository {
    /** Creates a profile for the signed-in user with [username] and an optional [displayName]. */
    suspend fun createProfile(
        username: String,
        displayName: String? = null,
    ): AppResult<User>

    /** Looks up [username] and returns a successful null when there is no match. */
    suspend fun findByUsername(username: String): AppResult<User?>

    /** Fetches the signed-in user's profile, or returns a successful null if it is absent. */
    suspend fun fetchOwnProfile(): AppResult<User?>
}
