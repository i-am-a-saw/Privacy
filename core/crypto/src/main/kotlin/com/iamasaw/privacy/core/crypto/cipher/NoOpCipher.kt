package com.iamasaw.privacy.core.crypto.cipher

/** A development cipher for [CipherSuite.NONE_V0] that copies bytes without encrypting them. */
class NoOpCipher : MessageCipher {
    override val suite: CipherSuite = CipherSuite.NONE_V0

    /** Returns a copy of [plaintext] with the same byte values. */
    override fun encrypt(plaintext: ByteArray) = plaintext.copyOf()

    /** Returns a copy of [payload] with the same byte values. */
    override fun decrypt(payload: ByteArray) = payload.copyOf()
}
