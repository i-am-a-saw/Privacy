package com.iamasaw.privacy.core.crypto.cipher

/** A development cipher for [CipherSuite.NONE_V0] that copies bytes without encrypting them. */
class NoOpCipher : MessageCipher {
    override val suite: CipherSuite = CipherSuite.NONE_V0

    /** Returns a copy of legacy [plaintext] with the same byte values. */
    override suspend fun encrypt(
        plaintext: ByteArray,
        context: EncryptContext?,
    ): ByteArray = plaintext.copyOf()

    /** Returns a copy of legacy [payload] with the same byte values. */
    override suspend fun decrypt(
        payload: ByteArray,
        context: DecryptContext?,
    ): ByteArray = payload.copyOf()
}
