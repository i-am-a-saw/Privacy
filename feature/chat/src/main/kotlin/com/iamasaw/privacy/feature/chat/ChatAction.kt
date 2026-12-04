package com.iamasaw.privacy.feature.chat

import com.iamasaw.privacy.core.model.MessageId

sealed interface ChatAction {
    data class DraftChanged(
        val text: String,
    ) : ChatAction

    data object Send : ChatAction

    data class RetryMessage(
        val id: MessageId,
    ) : ChatAction

    data object MarkRead : ChatAction

    data object RetryLoading : ChatAction

    data object DismissError : ChatAction
}
