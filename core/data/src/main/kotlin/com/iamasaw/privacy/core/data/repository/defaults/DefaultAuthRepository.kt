package com.iamasaw.privacy.core.data.repository.defaults

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.mapper.runCatchingApp
import com.iamasaw.privacy.core.data.mapper.toSessionState
import com.iamasaw.privacy.core.data.repository.AuthRepository
import com.iamasaw.privacy.core.model.SessionState
import com.iamasaw.privacy.core.network.auth.AuthRemoteDataSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Delegates authentication to the remote source and exposes app session states and errors. */
@Singleton
class DefaultAuthRepository
    @Inject
    constructor(
        private val remote: AuthRemoteDataSource,
    ) : AuthRepository {
        /** Emits mapped session state, skipping consecutive duplicates. */
        override val sessionState: Flow<SessionState> =
            remote.sessionStatus.map { it.toSessionState() }.distinctUntilChanged()

        /** Requests a sign-in code for [phone] through the remote Auth service. */
        override suspend fun requestCode(phone: String): AppResult<Unit> = runCatchingApp { remote.requestCode(phone) }

        /** Submits [code] for [phone] to the remote Auth service and maps any failure. */
        override suspend fun verifyCode(
            phone: String,
            code: String,
        ): AppResult<Unit> = runCatchingApp { remote.verifyCode(phone, code) }

        /** Delegates sign-out to the remote Auth source and wraps the outcome in [AppResult]. */
        override suspend fun signOut(): AppResult<Unit> = runCatchingApp { remote.signOut() }
    }
