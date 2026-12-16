package com.iamasaw.privacy.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The new-message broadcast payload. Carries the message [id] and [conversationId] so inbox sync can
 * fetch the message.
 */
@Serializable
data class InboxMessageDto(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
)
