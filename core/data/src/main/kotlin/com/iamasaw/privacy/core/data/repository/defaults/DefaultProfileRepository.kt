package com.iamasaw.privacy.core.data.repository.defaults

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.mapper.runCatchingApp
import com.iamasaw.privacy.core.data.mapper.toUser
import com.iamasaw.privacy.core.data.repository.ProfileRepository
import com.iamasaw.privacy.core.model.User
import com.iamasaw.privacy.core.network.profile.ProfileRemoteDataSource
import javax.inject.Inject
import javax.inject.Singleton

/** Reads and creates profiles through the remote source and maps them to [User] models. */
@Singleton
class DefaultProfileRepository
    @Inject
    constructor(
        private val remote: ProfileRemoteDataSource,
    ) : ProfileRepository {
        /** Creates the remote profile with [username] and [displayName] and returns it as a [User]. */
        override suspend fun createProfile(
            username: String,
            displayName: String?,
        ): AppResult<User> =
            runCatchingApp {
                remote.createProfile(username, displayName).toUser()
            }

        /** Looks up [username] remotely and maps a matching profile to [User]. */
        override suspend fun findByUsername(username: String): AppResult<User?> =
            runCatchingApp {
                remote.findByUsername(username)?.toUser()
            }

        /** Fetches the active account's remote profile and maps it to [User] when present. */
        override suspend fun fetchOwnProfile(): AppResult<User?> =
            runCatchingApp {
                remote.fetchOwnProfile()?.toUser()
            }
    }
