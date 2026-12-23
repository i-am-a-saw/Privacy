package com.iamasaw.privacy.core.crypto

import com.iamasaw.privacy.core.crypto.envelope.Envelope
import com.iamasaw.privacy.core.crypto.envelope.EnvelopeCodec
import com.iamasaw.privacy.core.crypto.envelope.EnvelopeHeader
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.nio.ByteBuffer
import java.util.UUID

private const val HEADER_PREFIX_BYTES = 4
private const val HEADER_BYTES_ON_WIRE = 78
private const val CIPHERTEXT_LENGTH_OFFSET = HEADER_PREFIX_BYTES + HEADER_BYTES_ON_WIRE
private const val SIGNATURE_LENGTH_OFFSET = CIPHERTEXT_LENGTH_OFFSET + 4 + 3
private const val CIPHERTEXT_LIMIT = 64 * 1024

/** Verifies the version 1 byte layout, round trips, and rejection of malformed input. */
class EnvelopeCodecTest {
    private val header =
        EnvelopeHeader(
            senderId = UUID.fromString("00112233-4455-6677-8899-aabbccddeeff"),
            recipientId = UUID.fromString("10213243-5465-7687-98a9-bacbdcedfe0f"),
            conversationId = UUID.fromString("20413253-6475-8697-a8b9-cadbecfd0e1f"),
            messageId = UUID.fromString("30615263-7485-96a7-b8c9-daebfc0d1e2f"),
            createdAtMicros = 0x0102030405060708L,
        )

    private val envelope =
        Envelope(
            header = header,
            ciphertext = byteArrayOf(0x10, 0x20, 0x30),
            signature = ByteArray(64) { 0x5a },
        )

    /** Checks that all fields survive encoding and decoding. */
    @Test
    fun roundTripPreservesAllFields() {
        val encoded = EnvelopeCodec.encode(envelope)
        val decoded = EnvelopeCodec.decode(encoded)

        assertEquals(envelope.header, decoded.header)
        assertArrayEquals(envelope.ciphertext, decoded.ciphertext)
        assertArrayEquals(envelope.signature, decoded.signature)
        assertArrayEquals(encoded, EnvelopeCodec.encode(decoded))
    }

    /** Compares the header, signing input, and full envelope with fixed wire bytes. */
    @Test
    fun versionOneMatchesTheExpectedByteLayout() {
        val expectedHeaderHex =
            buildString {
                append("0161312d7631")
                append("00112233445566778899aabbccddeeff")
                append("102132435465768798a9bacbdcedfe0f")
                append("2041325364758697a8b9cadbecfd0e1f")
                append("30615263748596a7b8c9daebfc0d1e2f")
                append("0102030405060708")
            }
        val expectedSigningHex = "0000004e" + expectedHeaderHex + "00000003102030"
        val expectedEnvelopeHex = expectedSigningHex + "00000040" + "5a".repeat(64)

        assertArrayEquals(expectedHeaderHex.hexToByteArray(), EnvelopeCodec.encodeHeader(header))
        assertArrayEquals(
            expectedSigningHex.hexToByteArray(),
            EnvelopeCodec.encodeSigningInput(header, envelope.ciphertext),
        )
        assertArrayEquals(expectedEnvelopeHex.hexToByteArray(), EnvelopeCodec.encode(envelope))
    }

    /** Checks every shorter prefix of a valid envelope, including an empty prefix. */
    @Test
    fun everyTruncatedPrefixIsRejected() {
        val encoded = EnvelopeCodec.encode(envelope)

        for (length in encoded.indices) {
            assertThrows("Expected rejection at $length bytes", IllegalArgumentException::class.java) {
                EnvelopeCodec.decode(encoded.copyOf(length))
            }
        }
    }

    /** Verifies that the decoder rejects a version it does not support. */
    @Test
    fun unknownHeaderVersionIsRejected() {
        val encoded = EnvelopeCodec.encode(envelope)
        encoded[HEADER_PREFIX_BYTES] = 2

        assertThrows(IllegalArgumentException::class.java) {
            EnvelopeCodec.decode(encoded)
        }
    }

    /** Verifies that valid framing alone cannot make an unknown suite acceptable. */
    @Test
    fun unknownCipherSuiteIsRejected() {
        val encoded = EnvelopeCodec.encode(envelope)
        encoded[HEADER_PREFIX_BYTES + 1] = 'x'.code.toByte()

        assertThrows(IllegalArgumentException::class.java) {
            EnvelopeCodec.decode(encoded)
        }
    }

    /** Checks invalid lengths at each of the three length prefixes. */
    @Test
    fun invalidDeclaredLengthsAreRejected() {
        val encoded = EnvelopeCodec.encode(envelope)
        val badLengths =
            listOf(
                0 to (HEADER_BYTES_ON_WIRE + 1),
                CIPHERTEXT_LENGTH_OFFSET to -1,
                CIPHERTEXT_LENGTH_OFFSET to 0,
                CIPHERTEXT_LENGTH_OFFSET to Int.MAX_VALUE,
                SIGNATURE_LENGTH_OFFSET to 63,
                SIGNATURE_LENGTH_OFFSET to 65,
            )

        for ((offset, length) in badLengths) {
            val changed = encoded.copyOf()
            ByteBuffer.wrap(changed).putInt(offset, length)

            assertThrows("Invalid length $length at byte $offset", IllegalArgumentException::class.java) {
                EnvelopeCodec.decode(changed)
            }
        }
    }

    /** Verifies that the decoder consumes exactly one complete envelope. */
    @Test
    fun trailingBytesAreRejected() {
        val encoded = EnvelopeCodec.encode(envelope) + byteArrayOf(0)

        assertThrows(IllegalArgumentException::class.java) {
            EnvelopeCodec.decode(encoded)
        }
    }

    /** Verifies that the largest supported ciphertext survives a round trip. */
    @Test
    fun ciphertextAtTheLimitIsAccepted() {
        val largest = envelope.copy(ciphertext = ByteArray(CIPHERTEXT_LIMIT))
        val decoded = EnvelopeCodec.decode(EnvelopeCodec.encode(largest))

        assertArrayEquals(largest.ciphertext, decoded.ciphertext)
    }

    /** Checks the encoder's limits for ciphertext and signature length. */
    @Test
    fun invalidFieldSizesAreRejectedOnEncode() {
        assertThrows(IllegalArgumentException::class.java) {
            EnvelopeCodec.encode(envelope.copy(ciphertext = byteArrayOf()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            EnvelopeCodec.encode(envelope.copy(ciphertext = ByteArray(CIPHERTEXT_LIMIT + 1)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            EnvelopeCodec.encode(envelope.copy(signature = ByteArray(63)))
        }
    }
}
