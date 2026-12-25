package com.iamasaw.privacy.core.data.repository.defaults

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.common.time.Clock
import com.iamasaw.privacy.core.crypto.keys.identity.IDENTITY_KEY_ALGORITHM
import com.iamasaw.privacy.core.crypto.keys.identity.IdentityKeyManager
import com.iamasaw.privacy.core.data.mapper.runCatchingApp
import com.iamasaw.privacy.core.data.repository.CurrentChatUser
import com.iamasaw.privacy.core.data.repository.KeyRepository
import com.iamasaw.privacy.core.data.repository.PeerKeyPins
import com.iamasaw.privacy.core.data.repository.PeerKeyResult
import com.iamasaw.privacy.core.database.MessengerDatabase
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.dto.IdentityKeyDto
import com.iamasaw.privacy.core.network.identity.IdentityKeyRemoteDataSource
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** Publishes the local identity and keeps track of public key pairs pinned for peers. */
class DefaultKeyRepository
    @Inject
    internal constructor(
        private val manager: IdentityKeyManager,
        private val remote: IdentityKeyRemoteDataSource,
        private val database: MessengerDatabase,
        private val currentUser: CurrentChatUser,
        private val clock: Clock,
    ) : KeyRepository {
        private val peerPins = PeerKeyPins(database, currentUser, clock, remote::fetch)

        /** Loads or creates the local identity for [userId], then publishes its public keys. */
        override suspend fun ensurePublished(userId: UserId): AppResult<Unit> =
            runCatchingApp {
                val keys = manager.getOrCreatePublicKeys(userId.value)

                remote.publish(
                    IdentityKeyDto(
                        userId.value,
                        keys.agreement,
                        keys.signing,
                        IDENTITY_KEY_ALGORITHM,
                    ),
                )
            }

        /**
         * Refreshes the peer's public keys and maps lookup failures to the app's result type.
         */
        override suspend fun refreshPeerKey(
            ownerId: UserId,
            peerId: UserId,
        ): AppResult<PeerKeyResult> =
            runCatchingApp {
                peerPins.refresh(ownerId, peerId)
            }

        /**
         * Observes the local pin status for this account and peer.
         */
        override fun observePeerKeyChanged(
            ownerId: UserId,
            peerId: UserId,
        ): Flow<Boolean> = database.peerKeyDao().observeChanged(ownerId.value, peerId.value)

        /**
         * Applies an explicit acknowledgement through the pinning repository.
         */
        override suspend fun acknowledgePeerKeyChange(
            ownerId: UserId,
            peerId: UserId,
        ): AppResult<Boolean> =
            runCatchingApp {
                peerPins.acknowledgeChange(ownerId, peerId)
            }
    }
