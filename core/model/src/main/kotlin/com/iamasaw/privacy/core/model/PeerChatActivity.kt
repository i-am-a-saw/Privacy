package com.iamasaw.privacy.core.model

/**
 * Describes the peer's current activity in the open chat.
 *
 * [inChat] comes from Presence. [isTyping] stays true while a recent typing event is active.
 */
data class PeerChatActivity(
    val inChat: Boolean = false,
    val isTyping: Boolean = false,
)
