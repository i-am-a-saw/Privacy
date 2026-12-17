package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.PeerChatActivity
import com.iamasaw.privacy.core.model.UserId
import kotlinx.coroutines.flow.Flow

/** Exchanges Presence and typing activity for a conversation. */
interface ChatPresenceRepository {
    /**
     * Tracks [owner] in [conversationId] and reports activity from [peer] while collected.
     *
     * Uses [typingEdits] as signals that the local user edited the composer.
     */
    fun observePeer(
        conversationId: ConversationId,
        owner: UserId,
        peer: UserId,
        typingEdits: Flow<Unit>,
    ): Flow<PeerChatActivity>
}
