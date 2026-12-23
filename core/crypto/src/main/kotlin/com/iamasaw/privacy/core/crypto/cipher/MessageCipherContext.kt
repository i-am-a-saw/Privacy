package com.iamasaw.privacy.core.crypto.cipher

/**
 * Identifies a message, its conversation, and its two participants.
 */
data class MessageAddress(
    val senderId: String,
    val recipientId: String,
    val conversationId: String,
    val messageId: String,
)

/**
 * Supplies the message address, client timestamp, and recipient's pinned HPKE public key.
 */
data class EncryptContext(
    val address: MessageAddress,
    val createdAtMicros: Long,
    val recipientAgreementKey: ByteArray,
)

/**
 * Supplies the expected message address and the sender's pinned Ed25519 public key.
 */
data class DecryptContext(
    val address: MessageAddress,
    val senderSigningKey: ByteArray,
)
