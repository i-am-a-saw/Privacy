package com.iamasaw.privacy.core.crypto.cipher

/** Converts between plaintext and message payload bytes according to [suite]. */
interface MessageCipher {
    /**
     * Identifies the format stored with a payload.
     */
    val suite: CipherSuite

    /**
     * Encodes [plaintext], using [context] when the suite requires keys and a message address.
     */
    suspend fun encrypt(
        plaintext: ByteArray,
        context: EncryptContext? = null,
    ): ByteArray

    /**
     * Recovers plaintext from [payload], using [context] when the suite requires verification.
     */
    suspend fun decrypt(
        payload: ByteArray,
        context: DecryptContext? = null,
    ): ByteArray
}
