package com.iamasaw.privacy.core.crypto.envelope

import com.iamasaw.privacy.core.crypto.cipher.CipherSuite
import java.util.UUID

internal const val ENVELOPE_FORMAT_VERSION = 1

/**
 * Identifies a message and its participants inside a Phase A envelope.
 * [createdAtMicros] is the sender's creation time in epoch microseconds.
 * [version] selects the header layout, and [cipherSuite] identifies the encryption and signature suite.
 */
data class EnvelopeHeader(
    val senderId: UUID,
    val recipientId: UUID,
    val conversationId: UUID,
    val messageId: UUID,
    val createdAtMicros: Long,
    val version: Int = ENVELOPE_FORMAT_VERSION,
    val cipherSuite: CipherSuite = CipherSuite.A1_V1,
)

/**
 * Holds a message [header], its encrypted [ciphertext], and the sender's [signature].
 * Use [EnvelopeCodec] to convert these fields to and from the wire format.
 */
data class Envelope(
    val header: EnvelopeHeader,
    val ciphertext: ByteArray,
    val signature: ByteArray,
)
