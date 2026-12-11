package com.iamasaw.privacy.core.model

/** The state of an outgoing message as it is sent, delivered, or read. */
enum class MessageStatus {
    /** The message is queued locally for sending. */
    PENDING,

    /** The server accepted the message. */
    SENT,

    /** The recipient's device acknowledged delivery. */
    DELIVERED,

    /** The recipient's device reported the message as read. */
    READ,

    /** Sending failed and the message can be queued for retry. */
    FAILED,
    ;

    /**
     * Returns whether [next] is an allowed direct transition from this status.
     * A failed send can return to [PENDING] for retry. [READ] is final.
     */
    fun canTransitionTo(next: MessageStatus): Boolean =
        when (this) {
            PENDING -> next == SENT || next == FAILED
            SENT -> next == READ || next == DELIVERED
            DELIVERED -> next == READ
            READ -> false
            FAILED -> next == PENDING
        }
}
