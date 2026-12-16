package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import kotlinx.coroutines.flow.Flow

/**
 * A receipt is an acknowledgement that the recipient's app sends for a message.
 * Delivery means the app saved the message locally. Read means the app reported
 * the message as visible in an open chat.
 *
 * On the recipient's side, this repository queues and sends those acknowledgements.
 * On the sender's side, it applies receipts to outgoing messages so their status
 * can advance to delivered or read. It also fetches the latest server receipts
 * to catch up on updates missed while disconnected.
 * */
interface ReceiptRepository {
    /** Emits whether [owner] has receipts waiting for server acknowledgement. */
    fun observeHasPending(owner: UserId): Flow<Boolean>

    /** Sends queued receipts for [owner] and records the levels acknowledged by the server. */
    suspend fun flush(owner: UserId): AppResult<Unit>

    /** Queues read receipts for eligible incoming [messageIds] in [conversationId] for [owner]. */
    suspend fun queueRead(
        owner: UserId,
        conversationId: ConversationId,
        messageIds: Set<MessageId>,
    ): AppResult<Unit>

    /**
     * Applies [update] to a matching outgoing message. A successful `false` asks
     * the caller to sync the message and retry.
     */
    suspend fun applyUpdate(
        owner: UserId,
        update: ReceiptUpdate,
    ): AppResult<Boolean>

    /** Fetches current server receipts for [owner]'s outgoing messages and applies them locally. */
    suspend fun refreshOutgoing(owner: UserId): AppResult<Unit>
}
