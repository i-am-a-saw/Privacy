package com.iamasaw.privacy.core.data.repository.defaults

import com.iamasaw.privacy.core.data.repository.ChatPresenceRepository
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.PeerChatActivity
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.realtime.ChatPresenceConnection
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/** Adapts the app's IDs and typing signals to the network chat activity connection. */
@Singleton
class DefaultChatPresenceRepository
    @Inject
    internal constructor(
        private val connection: ChatPresenceConnection,
    ) : ChatPresenceRepository {
        /** Passes the ID values and [typingEdits] to [connection]. */
        override fun observePeer(
            conversationId: ConversationId,
            owner: UserId,
            peer: UserId,
            typingEdits: Flow<Unit>,
        ): Flow<PeerChatActivity> =
            connection.observePeer(
                conversationId = conversationId.value,
                ownerId = owner.value,
                peerId = peer.value,
                typingEdits = typingEdits,
            )
    }
