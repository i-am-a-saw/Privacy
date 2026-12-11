package com.iamasaw.privacy.sync

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.repository.AuthRepository
import com.iamasaw.privacy.core.data.usecase.SignOutState
import com.iamasaw.privacy.core.data.usecase.SignOutUseCase
import com.iamasaw.privacy.core.model.SessionState
import com.iamasaw.privacy.core.model.UserId
import kotlinx.coroutines.flow.first
import javax.inject.Inject

interface SyncSession {
    suspend fun currentOwner(): UserId?

    suspend fun isCurrent(owner: UserId): Boolean
}

class DefaultSyncSession
    @Inject
    constructor(
        private val auth: AuthRepository,
        private val signOut: SignOutUseCase,
    ) : SyncSession {
        override suspend fun currentOwner(): UserId? {
            if (signOut.restoreIfNeeded() is AppResult.Failure) {
                return null
            }

            val state =
                auth.sessionState.first {
                    it != SessionState.Loading
                }

            return if (signOut.state.value == SignOutState.IDLE) {
                (state as? SessionState.SignedIn)?.userId
            } else {
                null
            }
        }

        override suspend fun isCurrent(owner: UserId): Boolean = owner == currentOwner()
    }
