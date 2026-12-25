package com.iamasaw.privacy.feature.contacts.qr

import org.junit.Assert.assertEquals
import org.junit.Test

class QrPayloadCodecTest {
    @Test
    fun validUsernamesRoundTrip() {
        val usernames = listOf("alice", "bob_123", "a".repeat(20))

        usernames.forEach { username ->
            assertEquals(
                QrDecodeResult.Success(username),
                QrPayloadCodec.decode(QrPayloadCodec.encode(username)),
            )
        }
    }

    @Test
    fun garbagePayloadsAreRejected() {
        val payloads =
            listOf(
                "",
                "alice",
                "https://example.com",
                "other:v1:alice",
                "msgr:v1:",
                "msgr:v1:ALICE",
                "msgr:v1:ab",
                "msgr:v1:alice:extra",
                "msgr:v01:alice",
                "msgr:v1:${"a".repeat(21)}",
                "x".repeat(129),
            )

        payloads.forEach { payload ->
            assertEquals(
                "Unexpected result for $payload",
                QrDecodeResult.Invalid,
                QrPayloadCodec.decode(payload),
            )
        }
    }

    /** Keeps both fields when a safety-number QR goes through the encoder and decoder. */
    @Test
    fun safetyNumberRoundTripsWithItsFingerprint() {
        val fingerprint = "0123456789abcdef".repeat(4)
        assertEquals(
            QrDecodeResult.Success("alice", fingerprint),
            QrPayloadCodec.decode(QrPayloadCodec.encode("alice", fingerprint)),
        )
    }

    /** Rejects a version 2 code with a missing or invalid fingerprint. */
    @Test
    fun safetyNumberRequiresAValidFingerprint() {
        assertEquals(QrDecodeResult.Invalid, QrPayloadCodec.decode("msgr:v2:alice"))
        assertEquals(QrDecodeResult.Invalid, QrPayloadCodec.decode("msgr:v2:alice:${"g".repeat(64)}"))
    }

    /** Reports an unsupported version for newer Messenger QR codes. */
    @Test
    fun futureVersionIsReportedSeparately() {
        assertEquals(
            QrDecodeResult.UnsupportedVersion,
            QrPayloadCodec.decode("msgr:v3:alice"),
        )
    }
}
