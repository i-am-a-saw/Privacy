package com.iamasaw.privacy.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A message row received from Supabase. [payload] contains the message body bytes, [cipherSuite]
 * tells the app how to interpret them, and [createdAt] is the server's creation time.
 */
@Serializable
data class MessageDto(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    @Serializable(with = ByteaSerializer::class) val payload: ByteArray,
    @SerialName("cipher_suite") val cipherSuite: String,
    @SerialName("created_at") val createdAt: String,
)

/**
 * An outgoing message prepared for insertion. Carries the sender, conversation, body bytes, and
 * cipher suite. The app reuses [id] on retries, and the server assigns the creation time.
 */
@Serializable
data class MessageInsertDto(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    @Serializable(with = ByteaSerializer::class) val payload: ByteArray,
    @SerialName("cipher_suite") val cipherSuite: String,
)

/**
 * The last server message processed by inbox sync. [createdAt] and [id] together let the next fetch
 * continue after that message, including when several messages share a timestamp.
 */
data class MessageCursorDto(
    val createdAt: String,
    val id: String,
)
