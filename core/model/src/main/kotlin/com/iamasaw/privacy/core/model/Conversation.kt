package com.iamasaw.privacy.core.model

import java.time.Instant

/**
 * A direct conversation with one peer, the latest message preview and timestamp,
 * and the local unread count.
 */
data class Conversation(
    val id: ConversationId,
    val peer: User,
    val lastMessagePreview: String? = null,
    val lastMessageAt: Instant? = null,
    val unreadCount: Int = 0,
)
