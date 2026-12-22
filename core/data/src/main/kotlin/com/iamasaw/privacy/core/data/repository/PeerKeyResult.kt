package com.iamasaw.privacy.core.data.repository

/** Reports whether a peer lookup found a public key pair the app may use. */
sealed interface PeerKeyResult {
    /** Carries the pinned pair and the time it was verified, when available. */
    data class Available(
        val userId: String,
        val algorithm: String,
        val agreementKey: ByteArray,
        val signingKey: ByteArray,
        val verifiedAtMicros: Long?,
    ) : PeerKeyResult

    /** The server returned no visible public key row for the peer. */
    data object Missing : PeerKeyResult

    /** The pin is blocked because the server presented a different key pair. */
    data object Changed : PeerKeyResult
}
