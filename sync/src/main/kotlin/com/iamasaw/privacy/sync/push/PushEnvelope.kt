package com.iamasaw.privacy.sync.push

import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.Base64

/** Holds the encoded envelope and timestamp in the push worker input. */
class PushEnvelope private constructor(
    val encoded: String,
    val createdAt: String,
) {
    /** Decodes this envelope or returns null when the Base64 is invalid. */
    internal fun decode(): ByteArray? =
        try {
            Base64.getDecoder().decode(encoded)
        } catch (_: IllegalArgumentException) {
            null
        }

    companion object {
        private const val MIN_ENCODED_LENGTH = 4
        private const val MAX_ENCODED_LENGTH = 4_000
        private const val MAX_TIMESTAMP_LENGTH = 40
        private val base64 = Regex("[A-Za-z0-9+/]+={0,2}")

        /** Validates optional push fields and normalizes the server timestamp. */
        fun parse(
            encoded: String?,
            createdAt: String?,
        ): PushEnvelope? {
            if (encoded == null || createdAt == null) return null

            return if (encoded.length in MIN_ENCODED_LENGTH..MAX_ENCODED_LENGTH &&
                base64.matches(encoded) &&
                createdAt.length in 1..MAX_TIMESTAMP_LENGTH
            ) {
                try {
                    PushEnvelope(encoded, Instant.parse(createdAt).toString())
                } catch (_: DateTimeParseException) {
                    null
                }
            } else {
                null
            }
        }
    }
}
