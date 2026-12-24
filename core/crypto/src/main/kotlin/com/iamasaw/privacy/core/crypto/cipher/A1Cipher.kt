package com.iamasaw.privacy.core.crypto.cipher

import com.google.crypto.tink.AccessesPartialKey
import com.google.crypto.tink.HybridDecrypt
import com.google.crypto.tink.HybridEncrypt
import com.google.crypto.tink.Key
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.PublicKeySign
import com.google.crypto.tink.PublicKeyVerify
import com.google.crypto.tink.hybrid.HpkePublicKey
import com.google.crypto.tink.signature.Ed25519PublicKey
import com.google.crypto.tink.util.Bytes
import com.iamasaw.privacy.core.common.dispatcher.Dispatcher
import com.iamasaw.privacy.core.common.dispatcher.MessengerDispatchers
import com.iamasaw.privacy.core.crypto.envelope.Envelope
import com.iamasaw.privacy.core.crypto.envelope.EnvelopeCodec
import com.iamasaw.privacy.core.crypto.envelope.EnvelopeHeader
import com.iamasaw.privacy.core.crypto.keys.identity.IdentityKeyStore
import com.iamasaw.privacy.core.crypto.keys.identity.IdentityKeysets
import com.iamasaw.privacy.core.crypto.keys.identity.agreementParameters
import com.iamasaw.privacy.core.crypto.keys.identity.identityTinkConfiguration
import com.iamasaw.privacy.core.model.UndecryptableReason
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException
import java.util.UUID
import javax.inject.Inject

/**
 * Encrypts direct messages with HPKE and authenticates their envelopes with Ed25519.
 */
class A1Cipher internal constructor(
    private val loadIdentity: suspend (String) -> IdentityKeysets?,
    private val ioDispatcher: CoroutineDispatcher,
) : MessageCipher {
    /**
     * Loads account identities from their wrapped device storage.
     */
    @Inject
    internal constructor(
        store: IdentityKeyStore,
        @Dispatcher(MessengerDispatchers.IO) ioDispatcher: CoroutineDispatcher,
    ) : this(store::load, ioDispatcher)

    /**
     * Identifies version one of the Phase A cipher suite.
     */
    override val suite: CipherSuite = CipherSuite.A1_V1

    /**
     * Encrypts [plaintext] for the recipient and signs the header and ciphertext as the sender.
     */
    @AccessesPartialKey
    override suspend fun encrypt(
        plaintext: ByteArray,
        context: EncryptContext?,
    ): ByteArray =
        withContext(ioDispatcher) {
            val input = requireNotNull(context) { "Missing encryption context" }
            val header = input.address.toHeader(input.createdAtMicros)
            val sender =
                checkNotNull(loadIdentity(input.address.senderId)) {
                    "Missing sender identity"
                }

            val recipientKey =
                HpkePublicKey.create(
                    agreementParameters,
                    Bytes.copyFrom(input.recipientAgreementKey),
                    null,
                )
            val encryptor =
                publicKeyset(recipientKey)
                    .getPrimitive(identityTinkConfiguration, HybridEncrypt::class.java)
            val ciphertext = encryptor.encrypt(plaintext, EnvelopeCodec.encodeHeader(header))

            val signer =
                sender.signing
                    .getPrimitive(identityTinkConfiguration, PublicKeySign::class.java)
            val signature = signer.sign(EnvelopeCodec.encodeSigningInput(header, ciphertext))

            EnvelopeCodec.encode(Envelope(header, ciphertext, signature))
        }

    /**
     * Validates [payload] against [context] and returns plaintext after signature verification.
     */
    @AccessesPartialKey
    override suspend fun decrypt(
        payload: ByteArray,
        context: DecryptContext?,
    ): ByteArray =
        withContext(ioDispatcher) {
            val input = requireNotNull(context) { "Missing decryption context" }
            val envelope = decodeEnvelope(payload)
            val header = envelope.header

            if (header != input.address.toHeader(header.createdAtMicros)) {
                throw MessageRejectedException(UndecryptableReason.ADDRESS_MISMATCH)
            }

            verifySignature(envelope, input.senderSigningKey)

            val recipient =
                checkNotNull(loadIdentity(input.address.recipientId)) {
                    "Missing recipient identity"
                }
            val decryptor =
                recipient.agreement
                    .getPrimitive(identityTinkConfiguration, HybridDecrypt::class.java)
            val headerBytes = EnvelopeCodec.encodeHeader(header)

            try {
                decryptor.decrypt(envelope.ciphertext, headerBytes)
            } catch (_: GeneralSecurityException) {
                throw MessageRejectedException(UndecryptableReason.DECRYPTION_FAILED)
            }
        }

    /**
     * Wraps an imported public [key] in a single-key Tink keyset.
     */
    private fun publicKeyset(key: Key): KeysetHandle =
        KeysetHandle
            .newBuilder()
            .setConfiguration(identityTinkConfiguration)
            .addEntry(KeysetHandle.importKey(key).withRandomId().makePrimary())
            .build()

    /**
     * Converts the address to the version one header with the given [createdAtMicros]
     */
    private fun MessageAddress.toHeader(createdAtMicros: Long): EnvelopeHeader =
        EnvelopeHeader(
            senderId = UUID.fromString(senderId),
            recipientId = UUID.fromString(recipientId),
            conversationId = UUID.fromString(conversationId),
            messageId = UUID.fromString(messageId),
            createdAtMicros = createdAtMicros,
        )

    /**
     * Parses [payload] and maps malformed wire data to a message rejection.
     */
    private fun decodeEnvelope(payload: ByteArray): Envelope =
        try {
            EnvelopeCodec.decode(payload)
        } catch (_: IllegalArgumentException) {
            throw MessageRejectedException(UndecryptableReason.MALFORMED_ENVELOPE)
        }

    /**
     * Verifies [envelope] with the sender's pinned public [signingKey].
     */
    private fun verifySignature(
        envelope: Envelope,
        signingKey: ByteArray,
    ) {
        val senderKey = Ed25519PublicKey.create(Bytes.copyFrom(signingKey))
        val verifier =
            publicKeyset(senderKey)
                .getPrimitive(identityTinkConfiguration, PublicKeyVerify::class.java)
        val signedBytes = EnvelopeCodec.encodeSigningInput(envelope.header, envelope.ciphertext)

        try {
            verifier.verify(envelope.signature, signedBytes)
        } catch (_: GeneralSecurityException) {
            throw MessageRejectedException(UndecryptableReason.INVALID_SIGNATURE)
        }
    }
}
