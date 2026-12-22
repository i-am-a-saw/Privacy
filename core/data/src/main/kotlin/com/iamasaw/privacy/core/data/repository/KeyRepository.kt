package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.model.UserId

/** Publishes the device's identity and checks the public keys pinned for direct-chat peers. */
interface KeyRepository {
    /** Ensures that [userId] has a saved private identity and a published public key pair. */
    suspend fun ensurePublished(userId: UserId): AppResult<Unit>

    /** Refreshes [peerId]'s public keys for [ownerId] and blocks a pair that differs from its pin. */
    suspend fun refreshPeerKey(
        ownerId: UserId,
        peerId: UserId,
    ): AppResult<PeerKeyResult>
}
