package com.iamasaw.privacy.core.model

/**
 * Identifies a user account across authentication and profile data.
 */
@JvmInline
value class UserId(
    val value: String,
)

/**
 * Identifies a conversation and associates its messages with it.
 */
@JvmInline
value class ConversationId(
    val value: String,
)

/**
 * Identifies a message across local storage, the server, and send retries.
 */
@JvmInline
value class MessageId(
    val value: String,
)
