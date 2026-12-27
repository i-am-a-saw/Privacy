package com.iamasaw.privacy.core.data.repository

import androidx.paging.PagingData
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.Message
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import kotlinx.coroutines.flow.Flow

/** Exposes paged chat history and manages outgoing sends, inbox sync, and local unread state. */
interface MessageRepository {
    /** Emits paged local message history for [conversationId]. */
    fun observeMessages(conversationId: ConversationId): Flow<PagingData<Message>>

    /** Saves [text] as a pending message in [conversationId] and returns its local ID. */
    suspend fun enqueueOutgoing(
        conversationId: ConversationId,
        text: String,
    ): AppResult<MessageId>

    /** Attempts to send the pending message identified by [messageId] and reports whether it needs another attempt. */
    suspend fun sendPending(messageId: MessageId): SendPendingResult

    /** Fetches new server messages and stores them in the local inbox. */
    suspend fun syncInbox(): AppResult<Unit>

    /** Requeues the failed message in [conversationId] using the original [messageId]. */
    suspend fun retryOutgoing(
        conversationId: ConversationId,
        messageId: MessageId,
    ): AppResult<Unit>

    /** Clears the local unread flags for messages in [conversationId]. */
    suspend fun markConversationRead(conversationId: ConversationId): AppResult<Unit>

    /**
     * Verifies and saves [push] using [owner]'s cached chat and peer pin.
     * Returns false when local information is insufficient and inbox sync is needed.
     */
    suspend fun acceptEncryptedPush(
        owner: UserId,
        push: EncryptedInboxPush,
    ): AppResult<Boolean>
}
