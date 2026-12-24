package com.iamasaw.privacy.core.model

/**
 * Identifies why an incoming message could not be opened. Names are stores in Room.
 */
enum class UndecryptableReason {
    /**
     * The app has no cipher registered for the server row's suite.
     */
    UNSUPPORTED_SUITE,

    /**
     * The payload could not be parsed as an envelope.
     */
    MALFORMED_ENVELOPE,

    /**
     * The envelope identifies a different message, conversation, or participant.
     */
    ADDRESS_MISMATCH,

    /**
     * The signature could not be verified with the pinned sender key.
     */
    INVALID_SIGNATURE,

    /**
     * The ciphertext could not be opened with the recipient's receiving key.
     */
    DECRYPTION_FAILED,

    /**
     * The decoded bytes could not be read as a supported message body.
     */
    INVALID_BODY,

    /**
     * The stores reason comes from a version this app cannot interpret.
     */
    UNKNOWN,
}
