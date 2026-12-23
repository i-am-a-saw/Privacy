package com.iamasaw.privacy.core.crypto.cipher

/** Looks up message ciphers by suite. Each suite may be registered only once. */
class CipherRegistry(
    ciphers: List<MessageCipher>,
) {
    private val ciphersBySuite = ciphers.associateBy { it.suite }

    init {
        require(ciphersBySuite.size == ciphers.size) {
            "Duplicate cipher suite registrations"
        }
    }

    /**
     * Returns the cipher registered for [suite].
     *
     * @throws IllegalArgumentException if the suite is unregistered.
     * */
    fun forSuite(suite: CipherSuite): MessageCipher =
        requireNotNull(ciphersBySuite[suite]) {
            "Unsupported cipher suite: ${suite.value}"
        }
}
