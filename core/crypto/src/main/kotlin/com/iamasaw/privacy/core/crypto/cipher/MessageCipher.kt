package com.iamasaw.privacy.core.crypto.cipher

/** Converts between plaintext and message payload bytes according to [suite]. */
interface MessageCipher {
    /** The identifier stored with payloads produced by this cipher. */
    val suite: CipherSuite

    /** Transforms [plaintext] into a payload using this cipher's suite. */
    fun encrypt(plaintext: ByteArray): ByteArray

    /** Recovers plaintext from [payload] using this cipher's suite. */
    fun decrypt(payload: ByteArray): ByteArray
}
