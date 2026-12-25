package com.iamasaw.privacy.feature.contacts.qr

import com.iamasaw.privacy.core.common.usernameRule.UsernameRule

private const val MAX_PAYLOAD_LENGTH = 128
private const val CONTACT_PARTS = 3
private const val SAFETY_PARTS = 4

/**
 * Reports the username and optional safety fingerprint read from a Messenger QR code.
 */
sealed interface QrDecodeResult {
    /**
     * Holds [username] and the full [fingerprint] when the code uses version 2.
     */
    data class Success(
        val username: String,
        val fingerprint: String? = null,
    ) : QrDecodeResult

    /**
     * The payload does not match the expected format.
     */
    data object Invalid : QrDecodeResult

    /**
     * The payload uses a Messenger QR version this app cannot read.
     */
    data object UnsupportedVersion : QrDecodeResult
}

/**
 * Encodes contact cards and safety-number QR payloads and reads both versions.
 */
object QrPayloadCodec {
    private val versionPattern = Regex("v[1-9][0-9]*")
    private val fingerprintPattern = Regex("[0-9a-f]{64}")

    /**
     * Encodes [username] as a contact card or includes a [fingerprint] for safety verification.
     */
    fun encode(
        username: String,
        fingerprint: String? = null,
    ): String {
        require(UsernameRule.isValid(username))
        if (fingerprint == null) return "msgr:v1:$username"

        require(fingerprintPattern.matches(fingerprint))
        return "msgr:v2:$username:$fingerprint"
    }

    /**
     * Reads one bounded [payload] and validates the fields required by its version.
     */
    fun decode(payload: String): QrDecodeResult {
        if (payload.length > MAX_PAYLOAD_LENGTH) return QrDecodeResult.Invalid

        val parts = payload.split(':')
        return when {
            parts.size < CONTACT_PARTS || parts[0] != "msgr" -> {
                QrDecodeResult.Invalid
            }

            !versionPattern.matches(parts[1]) || !UsernameRule.isValid(parts[2]) -> {
                QrDecodeResult.Invalid
            }

            parts[1] == "v1" -> {
                if (parts.size == CONTACT_PARTS) {
                    QrDecodeResult.Success(parts[2])
                } else {
                    QrDecodeResult.Invalid
                }
            }

            parts[1] == "v2" -> {
                val fingerprint = parts.last()
                if (parts.size == SAFETY_PARTS && fingerprintPattern.matches(fingerprint)) {
                    QrDecodeResult.Success(parts[2], fingerprint)
                } else {
                    QrDecodeResult.Invalid
                }
            }

            else -> {
                QrDecodeResult.UnsupportedVersion
            }
        }
    }
}
