package com.iamasaw.privacy.core.crypto.body

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Identifies the content type stored in a serialized [MessageBody]. */
@Serializable
enum class MessageBodyType {
    /** A plain-text message body, serialized as `text`. */
    @SerialName("text")
    TEXT,
}
