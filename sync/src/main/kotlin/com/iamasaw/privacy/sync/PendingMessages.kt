package com.iamasaw.privacy.sync

import com.iamasaw.privacy.core.database.dao.MessageDao
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import javax.inject.Inject

interface PendingMessages {
    suspend fun first(
        owner: UserId,
        conversation: ConversationId,
    ): MessageId?

    suspend fun conversations(owner: UserId): List<ConversationId>
}

class RoomPendingMessages
    @Inject
    constructor(
        private val messages: MessageDao,
    ) : PendingMessages {
        override suspend fun first(
            owner: UserId,
            conversation: ConversationId,
        ): MessageId? =
            messages.nextPending(owner.value, conversation.value)?.let {
                MessageId(it.id)
            }

        override suspend fun conversations(owner: UserId): List<ConversationId> =
            messages.pendingConversationIds(owner.value).map(::ConversationId)
    }
