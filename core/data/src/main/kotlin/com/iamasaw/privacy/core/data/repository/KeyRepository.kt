package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.model.UserId

/** Coordinates local identity creation and publication for the signed-in account. */
fun interface KeyRepository {
    /** Ensures that [userId] has a saved private identity and a published public key pair. */
    suspend fun ensurePublished(userId: UserId): AppResult<Unit>
}
