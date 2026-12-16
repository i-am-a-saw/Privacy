package com.iamasaw.privacy.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The receipt broadcast payload sent to the original sender. [id] identifies the message, [userId]
 * identifies the recipient who acknowledged it, and [readAt] distinguishes a read receipt from
 * delivery alone.
 */
@Serializable
internal data class ReceiptUpdatedDto(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("delivered_at") val deliveredAt: String,
    @SerialName("read_at") val readAt: String?,
)
