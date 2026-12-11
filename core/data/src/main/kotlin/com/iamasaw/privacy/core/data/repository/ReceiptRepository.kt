package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import kotlinx.coroutines.flow.Flow

interface ReceiptRepository {
    fun observePending(owner: UserId): Flow<Boolean>

    suspend fun flush(owner: UserId): AppResult<Unit>

    suspend fun queueRead(
        owner: UserId,
        conversationId: ConversationId,
        messageIds: Set<MessageId>,
    ): AppResult<Unit>

    /** Returns false when the caller should sync the message and retry the update. */
    suspend fun applyUpdate(
        owner: UserId,
        update: ReceiptUpdate,
    ): AppResult<Boolean>

    suspend fun refreshOutgoing(owner: UserId): AppResult<Unit>
}
