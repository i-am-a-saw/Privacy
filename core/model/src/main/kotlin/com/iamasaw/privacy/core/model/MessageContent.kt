package com.iamasaw.privacy.core.model

/**
 * The content carried by a [Message].
 */
sealed interface MessageContent {
    /** The text of a [Message] as displayed in chat. */
    data class Text(
        val text: String,
    ) : MessageContent

    /**
     * A timeline placeholder for a message the app rejected for [reason].
     */
    data class Undecryptable(
        val reason: UndecryptableReason,
    ) : MessageContent
}
