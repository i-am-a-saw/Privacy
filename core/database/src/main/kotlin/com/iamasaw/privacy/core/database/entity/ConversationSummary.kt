package com.iamasaw.privacy.core.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Embedded

/** A chat list query result combining [conversation] with its latest message
 * preview, message timestamp, and local unread count. The preview and timestamp
 * are null for an empty chat. [lastMessageUndecryptable] identifies a rejected latest row. */
data class ConversationSummary(
    @Embedded val conversation: ConversationEntity,
    @ColumnInfo(name = "last_message_preview") val lastMessagePreview: String?,
    @ColumnInfo(name = "last_message_at_micros") val lastMessageAtMicros: Long?,
    @ColumnInfo(name = "unread_count") val unreadCount: Int,
    @ColumnInfo(name = "last_message_undecryptable") val lastMessageUndecryptable: Boolean = false,
)
