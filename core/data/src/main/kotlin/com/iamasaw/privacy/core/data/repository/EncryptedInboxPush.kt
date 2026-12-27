package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId

class EncryptedInboxPush(
    val conversationId: ConversationId,
    val messageId: MessageId,
    val createdAt: String,
    val envelope: ByteArray,
)

