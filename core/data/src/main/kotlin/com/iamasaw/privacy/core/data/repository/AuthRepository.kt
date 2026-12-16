package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.model.SessionState
import kotlinx.coroutines.flow.Flow

/** Exposes session changes and the operations for signing in by phone and signing out. */
interface AuthRepository {
    /** Emits the current authentication state as it changes. */
    val sessionState: Flow<SessionState>

    /** Requests a one-time sign-in code for [phone]. */
    suspend fun requestCode(phone: String): AppResult<Unit>

    /** Verifies [code] for [phone] to establish an authenticated session. */
    suspend fun verifyCode(
        phone: String,
        code: String,
    ): AppResult<Unit>

    /** Ends the current authentication session. */
    suspend fun signOut(): AppResult<Unit>
}
