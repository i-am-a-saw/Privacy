package com.iamasaw.privacy.core.crypto.body

import kotlinx.serialization.json.Json

/** Converts message bodies to and from UTF-8 JSON bytes. */
class MessageBodyCodec {
    private val json = Json { ignoreUnknownKeys = true }

    /** Encodes [body] ad a UTF-8 JSON byte array. */
    fun encode(body: MessageBody): ByteArray = json.encodeToString(MessageBody.serializer(), body).encodeToByteArray()

    /**
     * Decodes [payload] as a UTF-8 JSON message body.
     * Ignores unknown fields and rejects invalid UTF-8 or malformed bodies.
     */
    fun decode(payload: ByteArray): MessageBody =
        json.decodeFromString(
            MessageBody.serializer(),
            payload.decodeToString(throwOnInvalidSequence = true),
        )
}
