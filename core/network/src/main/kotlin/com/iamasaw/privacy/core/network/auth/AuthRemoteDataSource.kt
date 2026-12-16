package com.iamasaw.privacy.core.network.auth

import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.StateFlow

/** Exposes the backend session state and operations for signing in with a phone code and signing out. */
interface AuthRemoteDataSource {
    /** Holds the current authentication status and emits changes to observers. */
    val sessionStatus: StateFlow<SessionStatus>

    /** Requests a one-time sign-in code for [phone]. */
    suspend fun requestCode(phone: String)

    /** Verifies [code] for [phone] to establish an authenticated session. */
    suspend fun verifyCode(
        phone: String,
        code: String,
    )

    /** Ends the session for this installation and clears its saved authentication state. */
    suspend fun signOut()
}
