package com.iamasaw.privacy.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A stored server receipt for [messageId] and recipient [userId]. [deliveredAt] records delivery, and
 * [readAt] is filled when the server accepts a read acknowledgement.
 */
@Serializable
data class MessageReceiptDto(
    @SerialName("message_id") val messageId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("delivered_at") val deliveredAt: String,
    @SerialName("read_at") val readAt: String?,
)
