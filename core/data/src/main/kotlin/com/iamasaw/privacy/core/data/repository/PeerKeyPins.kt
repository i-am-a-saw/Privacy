package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.common.time.Clock
import com.iamasaw.privacy.core.crypto.keys.identity.IDENTITY_KEY_ALGORITHM
import com.iamasaw.privacy.core.data.mapper.toEpochMicros
import com.iamasaw.privacy.core.database.MessengerDatabase
import com.iamasaw.privacy.core.database.entity.PeerKeyEntity
import com.iamasaw.privacy.core.database.entity.PeerKeyStatus
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.dto.IdentityKeyDto

private const val PUBLIC_KEY_BYTES = 32

/** Checks server keys against the local pin for the active account and peer. */
internal class PeerKeyPins(
    private val database: MessengerDatabase,
    private val currentUser: CurrentChatUser,
    private val clock: Clock,
    private val fetch: suspend (String) -> IdentityKeyDto?,
) {
    private val pins = database.peerKeyDao()

    suspend fun refresh(
        ownerId: UserId,
        peerId: UserId,
    ): PeerKeyResult {
        require(ownerId != peerId) { "Cannot pin your own identity as a peer" }
        currentUser.check(ownerId)

        if (pins.find(ownerId.value, peerId.value)?.status == PeerKeyStatus.CHANGED) {
            return PeerKeyResult.Changed
        }

        val published = fetch(peerId.value)
        require(published == null || published.userId == peerId.value) {
            "Unexpected peer identity"
        }

        return database.chatTransaction {
            currentUser.check(ownerId)
            val pinned = pins.find(ownerId.value, peerId.value)

            when {
                pinned?.status == PeerKeyStatus.CHANGED -> {
                    PeerKeyResult.Changed
                }

                published == null -> {
                    PeerKeyResult.Missing
                }

                pinned == null -> {
                    insertFirstPin(ownerId, published)
                }

                pinned.matches(published) -> {
                    pinned.toAvailable()
                }

                else -> {
                    pins.markChanged(ownerId.value, peerId.value)
                    PeerKeyResult.Changed
                }
            }
        }
    }

    /**
     * Accepts the published pair for [peerId] after [ownerId] confirms a blocked key change.
     * The replacement starts unverified.
     */
    suspend fun acknowledgeChange(
        ownerId: UserId,
        peerId: UserId,
    ): Boolean {
        require(ownerId != peerId)
        currentUser.check(ownerId)

        val blocked =
            pins
                .find(ownerId.value, peerId.value)
                ?.takeIf { it.status == PeerKeyStatus.CHANGED }
        val published = blocked?.let { fetch(peerId.value) }
        if (blocked == null || published == null) return false

        require(published.userId == peerId.value)
        requireValidPublicKeys(published)

        val previousKeys =
            IdentityKeyDto(
                userId = blocked.userId,
                agreementKey = blocked.agreementKey,
                signingKey = blocked.signingKey,
                algorithm = blocked.algorithm,
            )

        return database.chatTransaction {
            currentUser.check(ownerId)

            val current = pins.find(ownerId.value, peerId.value)
            if (current == null || current.status != PeerKeyStatus.CHANGED) {
                return@chatTransaction false
            }

            if (current.firstSeenAtMicros != blocked.firstSeenAtMicros || !current.matches(previousKeys)) {
                return@chatTransaction false
            }

            pins.update(
                current.copy(
                    algorithm = published.algorithm,
                    agreementKey = published.agreementKey,
                    signingKey = published.signingKey,
                    firstSeenAtMicros = clock.now().toEpochMicros(),
                    verifiedAtMicros = null,
                    status = PeerKeyStatus.UNVERIFIED,
                ),
            ) == 1
        }
    }

    /**
     * Validates and stores the first published pair for this peer under [ownerId]
     */
    private suspend fun insertFirstPin(
        ownerId: UserId,
        published: IdentityKeyDto,
    ): PeerKeyResult.Available {
        requireValidPublicKeys(published)

        val pin =
            PeerKeyEntity(
                ownerId.value,
                published.userId,
                published.algorithm,
                published.agreementKey,
                published.signingKey,
                clock.now().toEpochMicros(),
                null,
                PeerKeyStatus.UNVERIFIED,
            )

        pins.insert(pin)
        return pin.toAvailable()
    }

    /**
     * Compares the published algorithm and both raw keys with the pinned values.
     */
    private fun PeerKeyEntity.matches(published: IdentityKeyDto): Boolean =
        algorithm == published.algorithm &&
            agreementKey.contentEquals(published.agreementKey) &&
            signingKey.contentEquals(published.signingKey)

    /**
     * Returns the key material and verification time from the saved pin.
     */
    private fun PeerKeyEntity.toAvailable(): PeerKeyResult.Available =
        PeerKeyResult.Available(
            userId,
            algorithm,
            agreementKey,
            signingKey,
            verifiedAtMicros,
        )

    /**
     * Checks that [published] contains the supported algorithm and both raw public keys.
     */
    private fun requireValidPublicKeys(published: IdentityKeyDto) {
        require(published.algorithm == IDENTITY_KEY_ALGORITHM) { "Unsupported peer key algorithm" }
        require(published.agreementKey.size == PUBLIC_KEY_BYTES) { "Invalid agreement key length" }
        require(published.signingKey.size == PUBLIC_KEY_BYTES) { "Invalid signing key length" }
    }
}
