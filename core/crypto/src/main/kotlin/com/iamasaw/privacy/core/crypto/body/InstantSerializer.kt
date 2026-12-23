package com.iamasaw.privacy.core.crypto.body

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.Instant
import java.time.format.DateTimeParseException

/** Serializes message timestamps as ISO-8601 strings. */
internal object InstantSerializer : KSerializer<Instant> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("java.time.Instant", PrimitiveKind.STRING)

    /** writes [value] as an ISO-8601 string using [encoder]. */
    override fun serialize(
        encoder: Encoder,
        value: Instant,
    ) {
        encoder.encodeString(value.toString())
    }

    /**
     * Reads an instant from the string supplied by [decoder].
     *
     * @throws SerializationException if the string is not a valid instant.
     * */
    override fun deserialize(decoder: Decoder): Instant =
        try {
            Instant.parse(decoder.decodeString())
        } catch (exception: DateTimeParseException) {
            throw SerializationException("Invalid client timestamp", exception)
        }
}
