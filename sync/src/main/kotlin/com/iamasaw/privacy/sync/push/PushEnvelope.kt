package com.iamasaw.privacy.sync.push

import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.Base64

class PushEnvelope private constructor(
    val encoded: String,
    val createdAt: String,
) {
    internal fun decode(): ByteArray? =
        try {
            Base64.getDecoder().decode(encoded)
        } catch (_: IllegalArgumentException) {
            null
        }

    companion object {
        private const val MAX_ENCODED_LENGTH = 4_000
        private const val MAX_TIMESTAMP_LENGTH = 40
        private val base64 = Regex("[A-Za-z0-9+/]+={0,2}")

        fun parse(
            encoded: String?,
            createdAt: String?,
        ): PushEnvelope? {
            if (encoded == null || createdAt == null) return null
            if (encoded.length !in 4..MAX_ENCODED_LENGTH || !base64.matches(encoded)) {
                return null
            }
            if (createdAt.length !in 1..MAX_TIMESTAMP_LENGTH) return null

            return try {
                PushEnvelope(encoded, Instant.parse(createdAt).toString())
            } catch (_: DateTimeParseException) {
                null
            }
        }
    }
}