package com.iamasaw.privacy.core.notifications

import com.iamasaw.privacy.core.model.ConversationId

data class NotificationMessage(
    val senderName: String,
    val text: String,
    val sentAtEpochMillis: Long,
)

data class ConversationNotification(
    val conversationId: ConversationId,
    val messages: List<NotificationMessage>,
)
