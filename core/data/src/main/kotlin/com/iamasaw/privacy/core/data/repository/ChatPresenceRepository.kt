package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.UserId
import kotlinx.coroutines.flow.Flow

/** Publishes the local user's Presence and observes the peer in a conversation. */
interface ChatPresenceRepository {
    /**
     * Tracks [owner] in [conversationId] while the returned flow is collected.
     *
     * Emits `true` while [peer] has a connection in the conversation and `false` when the peer
     * leaves or Presence becomes unavailable. Cancelling collection ends local tracking.
     */
    fun observePeer(
        conversationId: ConversationId,
        owner: UserId,
        peer: UserId,
    ): Flow<Boolean>
}
