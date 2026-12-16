package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.common.result.AppResult

/** Clears account data from the device and records whether sign-out still needs to finish. */
interface LocalDataRepository {
    /** Reads whether a previous sign-out still needs to finish. */
    suspend fun isSignOutPending(): AppResult<Boolean>

    /** Persists the pending sign-out marker before account cleanup starts. */
    suspend fun beginSignOut(): AppResult<Unit>

    /** Clears the account's cached data and preferences while preserving the pending sign-out marker. */
    suspend fun clearUserData(): AppResult<Unit>

    /** Clears the pending sing-out marker after cleanup and sign-out finish. */
    suspend fun completeSignOut(): AppResult<Unit>
}
