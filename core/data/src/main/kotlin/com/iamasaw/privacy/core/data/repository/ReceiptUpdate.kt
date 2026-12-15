package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId

/**
 * A delivery or read receipt reported by the server for one outgoing message.
 * [messageId] identifies the message and [recipientId] identifies the account
 * that acknowledged it. [isRead] is true when the server receipt has a read
 * timestamp and false when it records delivery alone.
 *
 * Realtime events supply [conversationId] so the repository can check it against
 * the local message. Receipts fetched during catch-up can omit it.
 * */
data class ReceiptUpdate(
    val messageId: MessageId,
    val recipientId: UserId,
    val isRead: Boolean,
    val conversationId: ConversationId? = null,
)
