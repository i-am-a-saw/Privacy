package com.iamasaw.privacy.core.crypto

/** Identifies the cipher used to produce a message payload. */
@JvmInline
value class CipherSuite(
    val value: String,
) {
    /** Defines the suite identifiers used by the app. */
    companion object {
        /** The development suite that preserves the original payload bytes. */
        val NONE_V0 = CipherSuite("none-v0")
    }
}
