package com.iamasaw.privacy.core.common.error

/** Describes why an app operation failed so callers can respond to the failure. */
sealed interface AppError {
    /** A network failure prevented the operation from completing. */
    data object NoNetwork : AppError

    /** The sign-in code could not be verified, for example because it expired. */
    data object InvalidCode : AppError

    /** The server rejected the request because a rate limit was reached. */
    data object RateLimited : AppError

    /** The requested username is already in use. */
    data object UsernameTaken : AppError

    /** Clearing the account's local data did not complete. */
    data object LocalDataCleanupFailed : AppError

    /** A failure without a more specific error type, with its [cause] when available. */
    data class Unknown(
        val cause: Throwable? = null,
    ) : AppError
}
