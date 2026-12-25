package com.iamasaw.privacy.feature.chat

import com.iamasaw.privacy.core.model.Conversation
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId

data class ChatUiState(
    val conversation: Conversation? = null,
    val ownerId: UserId? = null,
    val loading: Boolean = true,
    val draft: String = "",
    val saving: Boolean = false,
    val retrying: Set<MessageId> = emptySet(),
    val error: ChatError? = null,
    val peerKeyChanged: Boolean? = null,
    val acceptingPeerKeys: Boolean = false,
    val acceptPeerKeysFailed: Boolean = false,
) {
    /** Allows outgoing actions once Room confirms the peer's pin is usable. */
    val canSendWithPeerKeys: Boolean
        get() = peerKeyChanged == false && !acceptingPeerKeys

}

enum class ChatError {
    LOAD,
    SEND,
    RETRY,
    READ,
}
