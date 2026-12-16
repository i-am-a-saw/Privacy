package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.data.usecase.SignOutState
import com.iamasaw.privacy.core.data.usecase.SignOutUseCase
import com.iamasaw.privacy.core.model.SessionState
import com.iamasaw.privacy.core.model.UserId
import io.ktor.utils.io.CancellationException
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Resolves the current chat account and guards operations against session changes. */
internal class CurrentChatUser
    @Inject
    constructor(
        private val auth: AuthRepository,
        private val signOut: SignOutUseCase,
    ) {
        /**
         * Waits for authentication to resolve and returns the signed-in user ID.
         * Cancels if the session is unavailable.
         */
        suspend fun requireId(): UserId {
            requireReady()

            val state =
                auth.sessionState.first {
                    it != SessionState.Loading
                }

            requireReady()

            return (state as? SessionState.SignedIn)?.userId
                ?: throw CancellationException("No authenticated chat user")
        }

        /** Cancels the chat operation unless the sign-out state is idle. */
        private fun requireReady() {
            if (signOut.state.value != SignOutState.IDLE) {
                throw CancellationException(
                    "Chat is unavailable during session cleanup",
                )
            }
        }

        /** Cancels the operation if the authenticated account differs from [expected]. */
        suspend fun check(expected: UserId) {
            if (requireId() != expected) {
                throw CancellationException(
                    "The authenticated chat user changed",
                )
            }
        }
    }
