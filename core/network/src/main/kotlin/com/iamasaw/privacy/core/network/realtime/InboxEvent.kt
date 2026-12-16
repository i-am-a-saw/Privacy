package com.iamasaw.privacy.core.network.realtime

/** A connection or message event from the signed-in user's private Realtime inbox. */
sealed interface InboxEvent {
    /**
     * The private inbox subscription is ready. The sync layer uses this event to fetch messages and
     * receipts that may have arrived while disconnected.
     */
    data object Connected : InboxEvent

    /**
     * Signals that a new message with [messageId] exists in [conversationId]. The sync layer fetches
     * the message through the inbox API.
     */
    data class MessageCreated(
        val messageId: String,
        val conversationId: String,
    ) : InboxEvent

    /**
     * Reports that [recipientId] acknowledged an outgoing [messageId] in [conversationId]. [isRead]
     * is true for a read receipt and false for delivery.
     */
    data class ReceiptUpdated(
        val messageId: String,
        val conversationId: String,
        val recipientId: String,
        val isRead: Boolean,
    ) : InboxEvent
}
