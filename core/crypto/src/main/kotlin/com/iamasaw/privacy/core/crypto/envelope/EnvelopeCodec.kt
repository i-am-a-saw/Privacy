package com.iamasaw.privacy.core.crypto.envelope

import com.iamasaw.privacy.core.crypto.cipher.CipherSuite
import java.nio.ByteBuffer
import java.util.UUID

private const val SUITE_BYTES = 5
private const val UUID_BYTES = 2 * Long.SIZE_BYTES
private const val HEADER_BYTES = Byte.SIZE_BYTES + SUITE_BYTES + 4 * UUID_BYTES + Long.SIZE_BYTES
private const val MAX_CIPHERTEXT_BYTES = 64 * 1024
private const val SIGNATURE_BYTES = 64
private const val MAX_ENVELOPE_BYTES = 3 * Int.SIZE_BYTES + HEADER_BYTES + MAX_CIPHERTEXT_BYTES + SIGNATURE_BYTES

private val phaseASuiteBytes = CipherSuite.A1_V1.value.encodeToByteArray()

/**
 * Encodes and parses version 1 Phase A envelopes.
 *
 * The header contains the version, suite, four UUIDs, and client timestamp.
 * The wire format prefixes the header, ciphertext, and signature with their big-endian byte lengths.
 * A decoded envelope still needs signature verification and decryption before its contents can be trusted.
 */
object EnvelopeCodec {
    /**
     * Encodes the header, ciphertext, and signature of [envelope] in wire order.
     *
     * @throws IllegalArgumentException if the envelope uses unsupported fields or invalid lengths.
     */
    fun encode(envelope: Envelope): ByteArray {
        require(envelope.signature.size == SIGNATURE_BYTES) { "Invalid signature length" }

        val signingInput = encodeSigningInput(envelope.header, envelope.ciphertext)
        return ByteBuffer
            .allocate(signingInput.size + Int.SIZE_BYTES + SIGNATURE_BYTES)
            .apply {
                put(signingInput)
                putField(envelope.signature)
            }.array()
    }

    /**
     * Parses one complete envelope from [bytes].
     *
     * @throws IllegalArgumentException if any field is invalid, truncated, or followed by extra bytes.
     */
    fun decode(bytes: ByteArray): Envelope {
        require(bytes.size <= MAX_ENVELOPE_BYTES) { "Envelope is too large" }

        val buffer = ByteBuffer.wrap(bytes)
        val header = decodeHeader(buffer.readField("header", HEADER_BYTES..HEADER_BYTES))
        val ciphertext = buffer.readField("ciphertext", 1..MAX_CIPHERTEXT_BYTES)
        val signature = buffer.readField("signature", SIGNATURE_BYTES..SIGNATURE_BYTES)
        require(!buffer.hasRemaining()) { "Unexpected bytes after the envelope" }

        return Envelope(header, ciphertext, signature)
    }

    /**
     * Encodes [header] as the canonical bytes used for HPKE context information.
     */
    fun encodeHeader(header: EnvelopeHeader): ByteArray {
        require(header.version == ENVELOPE_FORMAT_VERSION) { "Unsupported envelope version" }
        require(header.cipherSuite == CipherSuite.A1_V1) { "Unsupported envelope cipher suite" }

        return ByteBuffer
            .allocate(HEADER_BYTES)
            .apply {
                put(header.version.toByte())
                put(phaseASuiteBytes)
                putUuid(header.senderId)
                putUuid(header.recipientId)
                putUuid(header.conversationId)
                putUuid(header.messageId)
                putLong(header.createdAtMicros)
            }.array()
    }

    fun encodeSigningInput(
        header: EnvelopeHeader,
        ciphertext: ByteArray,
    ): ByteArray {
        require(ciphertext.size in 1..MAX_CIPHERTEXT_BYTES) { "Invalid ciphertext length" }

        val headerBytes = encodeHeader(header)
        return ByteBuffer
            .allocate(2 * Int.SIZE_BYTES + headerBytes.size + ciphertext.size)
            .apply {
                putField(headerBytes)
                putField(ciphertext)
            }.array()
    }

    /**
     * Parses a fixed-size header from [bytes] and checks its version and suite before reading its IDs.
     */
    private fun decodeHeader(bytes: ByteArray): EnvelopeHeader {
        val buffer = ByteBuffer.wrap(bytes)
        val version = buffer.get().toUByte().toInt()
        require(version == ENVELOPE_FORMAT_VERSION) { "Unsupported envelope version" }

        val suite = ByteArray(SUITE_BYTES)
        buffer.get(suite)
        require(suite.contentEquals(phaseASuiteBytes)) { "Unsupported envelope cipher suite" }

        return EnvelopeHeader(
            senderId = buffer.readUuid(),
            recipientId = buffer.readUuid(),
            conversationId = buffer.readUuid(),
            messageId = buffer.readUuid(),
            createdAtMicros = buffer.long,
            version = version,
            cipherSuite = CipherSuite.A1_V1,
        )
    }

    /**
     * Appends the byte length of [bytes] followed by their contents.
     */
    private fun ByteBuffer.putField(bytes: ByteArray) {
        putInt(bytes.size)
        put(bytes)
    }

    /**
     * Reads [name] after checking that its declared length is in [allowedSize] and fits the input.
     */
    private fun ByteBuffer.readField(
        name: String,
        allowedSize: IntRange,
    ): ByteArray {
        require(remaining() >= Int.SIZE_BYTES) { "Missing $name length" }
        val length = int
        require(length in allowedSize) { "Invalid $name length" }
        require(length <= remaining()) { "Truncated $name" }

        return ByteArray(length).also { get(it) }
    }

    /**
     * Appends the two 64-bit halves of [id] in wire order.
     */
    private fun ByteBuffer.putUuid(id: UUID) {
        putLong(id.mostSignificantBits)
        putLong(id.leastSignificantBits)
    }

    /**
     * Reads a UUID written as two consecutive big-endian 64-bit values.
     */
    private fun ByteBuffer.readUuid(): UUID = UUID(long, long)
}
