package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.common.time.Clock
import com.iamasaw.privacy.core.crypto.keys.identity.IDENTITY_KEY_ALGORITHM
import com.iamasaw.privacy.core.crypto.keys.identity.IdentityKeyManager
import com.iamasaw.privacy.core.crypto.keys.identity.IdentityPublicKeys
import com.iamasaw.privacy.core.crypto.keys.identity.SafetyNumberCalculator
import com.iamasaw.privacy.core.data.mapper.runCatchingApp
import com.iamasaw.privacy.core.data.mapper.toEpochMicros
import com.iamasaw.privacy.core.database.MessengerDatabase
import com.iamasaw.privacy.core.database.entity.ConversationEntity
import com.iamasaw.privacy.core.database.entity.PeerKeyStatus
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.SafetyNumber
import com.iamasaw.privacy.core.model.UserId
import javax.inject.Inject

/**
 * Describes whether the current chat has a usable safety number.
 */
sealed interface SafetyNumberLookup {
    /**
     * Supplies the comparison value, QR username, peer label, and current verification state.
     */
    data class Ready(
        val number: SafetyNumber,
        val ownerUsername: String,
        val peerName: String,
        val verified: Boolean,
    ) : SafetyNumberLookup

    /**
     * The peer has no visible public identity yet.
     */
    data object Missing : SafetyNumberLookup

    /**
     * The peer's public identity differs from the saved pin.
     */
    data object Changed : SafetyNumberLookup
}

/**
 * Calculates safety numbers and records matches for direct conversations on this device.
 */
class SafetyNumberRepository
    internal constructor(
        private val database: MessengerDatabase,
        private val currentUser: CurrentChatUser,
        private val loadLocalKeys: suspend (String) -> IdentityPublicKeys?,
        private val keys: KeyRepository,
        private val profiles: ProfileRepository,
        private val clock: Clock,
    ) {
        /** Reads the signed-in account's public keys from its saved device identity. */
        @Inject
        internal constructor(
            database: MessengerDatabase,
            currentUser: CurrentChatUser,
            identity: IdentityKeyManager,
            keys: KeyRepository,
            profiles: ProfileRepository,
            clock: Clock,
        ) : this(database, currentUser, identity::getSavedPublicKeys, keys, profiles, clock)

        private val pins = database.peerKeyDao()

        /**
         * Loads the safety number and verification status for [conversationId].
         */
        suspend fun load(conversationId: ConversationId): AppResult<SafetyNumberLookup> =
            runCatchingApp {
                val owner = currentUser.requireId()
                val chat = requireConversation(conversationId)
                val peer = UserId(chat.peerUserId)

                when (val pin = keys.refreshPeerKey(owner, peer).requireValue()) {
                    PeerKeyResult.Missing -> {
                        SafetyNumberLookup.Missing
                    }

                    PeerKeyResult.Changed -> {
                        SafetyNumberLookup.Changed
                    }

                    is PeerKeyResult.Available -> {
                        val profile = checkNotNull(profiles.fetchOwnProfile().requireValue())
                        check(profile.id == owner)
                        check(pin.algorithm == IDENTITY_KEY_ALGORITHM)

                        val localKeys = checkNotNull(loadLocalKeys(owner.value))
                        currentUser.check(owner)

                        SafetyNumberLookup.Ready(
                            number =
                                SafetyNumberCalculator.calculate(
                                    owner,
                                    localKeys,
                                    peer,
                                    IdentityPublicKeys(pin.agreementKey, pin.signingKey),
                                ),
                            ownerUsername = profile.username,
                            peerName = chat.peerDisplayName,
                            verified = pin.verifiedAtMicros != null,
                        )
                    }
                }
            }

        /**
         * Verifies the current pin when [username] and [fingerprint] match the selected chat.
         */
        suspend fun verify(
            conversationId: ConversationId,
            username: String,
            fingerprint: String,
        ): AppResult<Boolean> =
            runCatchingApp {
                val owner = currentUser.requireId()
                val chat = requireConversation(conversationId)

                val peer = UserId(chat.peerUserId)
                val refreshed = keys.refreshPeerKey(owner, peer).requireValue()

                if (
                    username != chat.peerUsername ||
                    refreshed !is PeerKeyResult.Available
                ) {
                    return@runCatchingApp false
                }

                val localKeys = checkNotNull(loadLocalKeys(owner.value))

                database.chatTransaction {
                    currentUser.check(owner)
                    val pin = pins.find(owner.value, peer.value)

                    if (pin == null || pin.status == PeerKeyStatus.CHANGED ||
                        pin.algorithm != IDENTITY_KEY_ALGORITHM
                    ) {
                        return@chatTransaction false
                    }

                    val expected =
                        SafetyNumberCalculator.calculate(
                            owner,
                            localKeys,
                            peer,
                            IdentityPublicKeys(pin.agreementKey, pin.signingKey),
                        )

                    if (expected.fingerprint != fingerprint) return@chatTransaction false

                    pins.markVerified(owner.value, peer.value, clock.now().toEpochMicros()) == 1
                }
            }

        /**
         * Finds the local chat whose peer defines the verification target.
         */
        private suspend fun requireConversation(id: ConversationId): ConversationEntity =
            checkNotNull(database.conversationDao().getById(id.value)) { "Conversation unavailable" }

        /**
         * Unwraps a successful lookup and lets the outer operation report a failed lookup.
         */
        private fun <T> AppResult<T>.requireValue(): T =
            when (this) {
                is AppResult.Success -> value
                is AppResult.Failure -> error("Safety-number lookup failed")
            }
    }
