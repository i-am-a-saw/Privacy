package com.iamasaw.privacy.core.model

/** The app's current authentication state. */
sealed interface SessionState {
    /** Authentication is unresolved during initialization or after a failed session refresh. */
    data object Loading : SessionState

    /** No authenticated session is available. */
    data object SignedOut : SessionState

    /** An authenticated session for the account identified by [userId]. */
    data class SignedIn(
        val userId: UserId,
    ) : SessionState
}
