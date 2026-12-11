package com.iamasaw.privacy.core.model

import java.time.Instant

/**
 * A message in a conversation with its sender, content, and status.
 * [serverCreatedAt] is null until a server timestamp is available.
 */
data class Message(
    val id: MessageId,
    val status: MessageStatus,
    val content: MessageContent,
    val senderId: UserId,
    val conversationId: ConversationId,
    val localCreatedAt: Instant,
    val serverCreatedAt: Instant?,
)
