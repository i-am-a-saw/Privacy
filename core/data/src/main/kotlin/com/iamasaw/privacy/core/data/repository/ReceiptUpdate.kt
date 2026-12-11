package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId

data class ReceiptUpdate(
    val messageId: MessageId,
    val recipientId: UserId,
    val isRead: Boolean,
    val conversationId: ConversationId? = null,
)
