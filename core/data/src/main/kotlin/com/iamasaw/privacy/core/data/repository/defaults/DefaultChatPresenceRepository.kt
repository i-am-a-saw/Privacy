package com.iamasaw.privacy.core.data.repository.defaults

import com.iamasaw.privacy.core.data.repository.ChatPresenceRepository
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.realtime.ChatPresenceConnection
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/** Adapts the app's conversation and user IDs to the network Presence connection. */
@Singleton
class DefaultChatPresenceRepository
    @Inject
    internal constructor(
        private val connection: ChatPresenceConnection,
    ) : ChatPresenceRepository {
        /** Passes the ID values to [connection] and returns its Presence flow. */
        override fun observePeer(
            conversationId: ConversationId,
            owner: UserId,
            peer: UserId,
        ): Flow<Boolean> =
            connection.observePeer(
                conversationId.value,
                owner.value,
                peer.value,
            )
    }
