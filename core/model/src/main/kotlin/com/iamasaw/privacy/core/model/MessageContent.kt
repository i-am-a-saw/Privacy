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

    /**
     * An image message backed by [attachment]
     */
    data class Image(
        val attachment: Attachment,
    ) : MessageContent

    /**
     * A file message backed by [attachment]
     */
    data class File(
        val attachment: Attachment,
    ) : MessageContent

    /**
     * A voice note backed by [attachment]
     */
    data class Voice(
        val attachment: Attachment,
    ) : MessageContent
}
