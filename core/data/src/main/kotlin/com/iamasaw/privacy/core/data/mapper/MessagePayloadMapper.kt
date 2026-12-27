package com.iamasaw.privacy.core.data.mapper

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.crypto.body.MessageBody
import com.iamasaw.privacy.core.crypto.body.MessageBodyCodec
import com.iamasaw.privacy.core.crypto.body.MessageBodyType
import com.iamasaw.privacy.core.crypto.cipher.CipherRegistry
import com.iamasaw.privacy.core.crypto.cipher.CipherSuite
import com.iamasaw.privacy.core.crypto.cipher.DecryptContext
import com.iamasaw.privacy.core.crypto.cipher.EncryptContext
import com.iamasaw.privacy.core.crypto.cipher.MessageAddress
import com.iamasaw.privacy.core.crypto.cipher.MessageCipher
import com.iamasaw.privacy.core.crypto.cipher.MessageRejectedException
import com.iamasaw.privacy.core.crypto.keys.identity.IDENTITY_KEY_ALGORITHM
import com.iamasaw.privacy.core.data.repository.KeyRepository
import com.iamasaw.privacy.core.data.repository.PeerKeyResult
import com.iamasaw.privacy.core.database.entity.MessageEntity
import com.iamasaw.privacy.core.model.MessageStatus
import com.iamasaw.privacy.core.model.UndecryptableReason
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.dto.MessageDto
import com.iamasaw.privacy.core.network.dto.MessageInsertDto
import java.time.Instant
import javax.inject.Inject

/** Maps local chat rows to encrypted inserts and verified server rows to local history. */
internal class MessagePayloadMapper
    @Inject
    constructor(
        private val codec: MessageBodyCodec,
        private val ciphers: CipherRegistry,
        private val keys: KeyRepository,
    ) {
        /** Encodes [message] as an A1 insert addressed to the conversation's peer. */
        suspend fun outgoing(
            message: MessageEntity,
            peer: UserId,
        ): MessageInsertDto {
            val owner = UserId(message.senderId)
            val key = requirePeerKey(owner, peer)
            val cipher = ciphers.forSuite(CipherSuite.A1_V1)
            val body =
                MessageBody(
                    type = MessageBodyType.TEXT,
                    text = message.text,
                    clientTime = message.localCreatedAtMicros.toInstantFromMicros(),
                )
            val context =
                EncryptContext(
                    address = MessageAddress(message.senderId, peer.value, message.conversationId, message.id),
                    createdAtMicros = message.localCreatedAtMicros,
                    recipientAgreementKey = key.agreementKey,
                )

            return MessageInsertDto(
                id = message.id,
                conversationId = message.conversationId,
                senderId = message.senderId,
                payload = cipher.encrypt(codec.encode(body), context),
                cipherSuite = cipher.suite.value,
            )
        }

        /**
         * Decodes [message] for [owner] and checks its A1 envelope against [peer].
         * A supplied [cachedSigningKey] allows verification without refreshing the peer pin.
         */
        suspend fun incoming(
            message: MessageDto,
            owner: UserId,
            peer: UserId,
            cachedSigningKey: ByteArray? = null,
        ): MessageEntity {
            val cipher = incomingCipher(message.cipherSuite)

            val context =
                if (cipher.suite == CipherSuite.A1_V1) {
                    if (message.senderId != peer.value) {
                        throw MessageRejectedException(UndecryptableReason.ADDRESS_MISMATCH)
                    }

                    DecryptContext(
                        address = MessageAddress(peer.value, owner.value, message.conversationId, message.id),
                        senderSigningKey = cachedSigningKey ?: requirePeerKey(owner, peer).signingKey,
                    )
                } else {
                    null
                }

            val body = decodeBody(cipher.decrypt(message.payload, context))
            val clientTimeMicros =
                try {
                    body.clientTime.toEpochMicros()
                } catch (_: ArithmeticException) {
                    throw MessageRejectedException(UndecryptableReason.INVALID_BODY)
                }

            return MessageEntity(
                id = message.id,
                conversationId = message.conversationId,
                senderId = message.senderId,
                text = body.text,
                localCreatedAtMicros = clientTimeMicros,
                serverCreatedAtMicros = Instant.parse(message.createdAt).toEpochMicros(),
                status = MessageStatus.SENT.name,
                isUnread = message.senderId != owner.value,
            )
        }

        /**
         * Keeps the timeline metadata of [message] and stores [reason] in place of its text.
         */
        fun undecryptable(
            message: MessageDto,
            reason: UndecryptableReason,
        ): MessageEntity {
            val serverTimeMicros = Instant.parse(message.createdAt).toEpochMicros()
            return MessageEntity(
                message.id,
                message.conversationId,
                message.senderId,
                "",
                serverTimeMicros,
                serverTimeMicros,
                MessageStatus.SENT.name,
                false,
                reason.name,
            )
        }

        /**
         * Applies [response]'s server timestamp to [local] after checking its message and sender IDs.
         */
        fun acknowledge(
            local: MessageEntity,
            response: MessageDto,
        ): MessageEntity {
            check(response.id == local.id && response.conversationId == local.conversationId) {
                "Unexpected acknowledged message"
            }
            check(response.senderId == local.senderId) { "Unexpected acknowledged sender" }
            ciphers.forSuite(CipherSuite(response.cipherSuite))

            return local.copy(
                serverCreatedAtMicros = Instant.parse(response.createdAt).toEpochMicros(),
                status = MessageStatus.SENT.name,
            )
        }

        /** Returns the usable pin for [peer] under [owner], or fails if the key lookup cannot be trusted. */
        private suspend fun requirePeerKey(
            owner: UserId,
            peer: UserId,
        ): PeerKeyResult.Available {
            val result = keys.refreshPeerKey(owner, peer)
            check(result is AppResult.Success) { "Could not load peer keys" }

            return when (val key = result.value) {
                is PeerKeyResult.Available -> {
                    require(key.userId == peer.value && key.algorithm == IDENTITY_KEY_ALGORITHM) {
                        "Unexpected peer identity"
                    }
                    key
                }

                PeerKeyResult.Missing -> {
                    error("Peer has not published an identity")
                }

                PeerKeyResult.Changed -> {
                    throw IllegalArgumentException("Peer identity changed")
                }
            }
        }

        /** Finds the cipher for [suite] or rejects a row in an unsupported format. */
        private fun incomingCipher(suite: String): MessageCipher =
            try {
                ciphers.forSuite(CipherSuite(suite))
            } catch (_: IllegalArgumentException) {
                throw MessageRejectedException(UndecryptableReason.UNSUPPORTED_SUITE)
            }

        /** Reads a text body from [bytes] and classifies invalid UTF-8 or body fields. */
        private fun decodeBody(bytes: ByteArray): MessageBody =
            try {
                codec.decode(bytes).also { require(it.type == MessageBodyType.TEXT) }
            } catch (_: CharacterCodingException) {
                throw MessageRejectedException(UndecryptableReason.INVALID_BODY)
            } catch (_: IllegalArgumentException) {
                throw MessageRejectedException(UndecryptableReason.INVALID_BODY)
            }
    }
