package com.iamasaw.privacy.core.crypto.cipher

import com.google.crypto.tink.AccessesPartialKey
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.hybrid.HpkePublicKey
import com.google.crypto.tink.signature.Ed25519Parameters
import com.google.crypto.tink.signature.Ed25519PublicKey
import com.iamasaw.privacy.core.crypto.envelope.EnvelopeCodec
import com.iamasaw.privacy.core.crypto.keys.identity.IdentityKeysets
import com.iamasaw.privacy.core.crypto.keys.identity.agreementParameters
import com.iamasaw.privacy.core.crypto.keys.identity.identityTinkConfiguration
import com.iamasaw.privacy.core.model.UndecryptableReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.UUID

/** Exercises the Phase A message cipher with real Tink keys held in memory. */
class A1CipherTest {
    private val address =
        MessageAddress(
            senderId = UUID.randomUUID().toString(),
            recipientId = UUID.randomUUID().toString(),
            conversationId = UUID.randomUUID().toString(),
            messageId = UUID.randomUUID().toString(),
        )
    private val alice = newIdentity()
    private val bob = newIdentity()
    private val sender = A1Cipher({ userId -> alice.takeIf { userId == address.senderId } }, Dispatchers.Unconfined)
    private val receiver = receiverWith(bob)
    private val decryptContext = DecryptContext(address, signingKey(alice))
    private val plaintext = "Hello, Bob".encodeToByteArray()

    /** Checks that Bob can verify and decrypt a payload produced by Alice. */
    @Test
    fun recipientOpensSignedMessage() =
        runBlocking {
            assertArrayEquals(plaintext, receiver.decrypt(encryptForBob(), decryptContext))
        }

    /** Rejects an envelope whose message ID differs from the fetched row's ID. */
    @Test
    fun envelopeForDifferentMessageIsRejected() {
        val wrongAddress = address.copy(messageId = UUID.randomUUID().toString())
        val payload = runBlocking { encryptForBob() }

        val failure =
            assertThrows(MessageRejectedException::class.java) {
                runBlocking { receiver.decrypt(payload, decryptContext.copy(address = wrongAddress)) }
            }
        assertEquals(UndecryptableReason.ADDRESS_MISMATCH, failure.reason)
    }

    /** Rejects an envelope signed with a key other than the expected sender's key. */
    @Test
    fun envelopeWithUnexpectedSigningKeyIsRejected() {
        val payload = runBlocking { encryptForBob() }
        val wrongKey = decryptContext.copy(senderSigningKey = signingKey(bob))

        val failure =
            assertThrows(MessageRejectedException::class.java) {
                runBlocking { receiver.decrypt(payload, wrongKey) }
            }
        assertEquals(UndecryptableReason.INVALID_SIGNATURE, failure.reason)
    }

    /** Rejects a validly signed envelope when the recipient has a different receiving key. */
    @Test
    fun envelopeWithDifferentRecipientKeyIsRejected() {
        val payload = runBlocking { encryptForBob() }
        val wrongReceiver = receiverWith(newIdentity())

        val failure =
            assertThrows(MessageRejectedException::class.java) {
                runBlocking { wrongReceiver.decrypt(payload, decryptContext) }
            }
        assertEquals(UndecryptableReason.DECRYPTION_FAILED, failure.reason)
    }

    /** Reports a malformed envelope when the length-prefixed fields are incomplete. */
    @Test
    fun truncatedEnvelopeIsRejected() {
        val failure =
            assertThrows(MessageRejectedException::class.java) {
                runBlocking { receiver.decrypt(byteArrayOf(0), decryptContext) }
            }
        assertEquals(UndecryptableReason.MALFORMED_ENVELOPE, failure.reason)
    }

    /** Rejects a changed ciphertext under the original envelope signature. */
    @Test
    fun changedCiphertextFailsSignatureVerification() {
        val original = EnvelopeCodec.decode(runBlocking { encryptForBob() })
        val changed = original.ciphertext.copyOf()
        changed[0] = (changed[0].toInt() xor 1).toByte()
        val payload = EnvelopeCodec.encode(original.copy(ciphertext = changed))

        val failure =
            assertThrows(MessageRejectedException::class.java) {
                runBlocking { receiver.decrypt(payload, decryptContext) }
            }
        assertEquals(UndecryptableReason.INVALID_SIGNATURE, failure.reason)
    }

    /** Encrypts the fixture message with Bob's public receiving key. */
    @AccessesPartialKey
    private suspend fun encryptForBob(): ByteArray {
        val bobKey = bob.agreement.publicKeysetHandle.primary.key as HpkePublicKey
        val context = EncryptContext(address, createdAtMicros = 1L, bobKey.publicKeyBytes.toByteArray())
        return sender.encrypt(plaintext, context)
    }

    /** Creates a receiver that can load [identity] only for Bob's account. */
    private fun receiverWith(identity: IdentityKeysets): A1Cipher =
        A1Cipher({ userId -> identity.takeIf { userId == address.recipientId } }, Dispatchers.Unconfined)

    /** Extracts the public Ed25519 verification key from [identity]. */
    @AccessesPartialKey
    private fun signingKey(identity: IdentityKeysets): ByteArray {
        val key = identity.signing.publicKeysetHandle.primary.key as Ed25519PublicKey
        return key.publicKeyBytes.toByteArray()
    }

    /** Generates a receiving key and a signing key with the production parameters. */
    private fun newIdentity(): IdentityKeysets =
        IdentityKeysets(
            agreement = KeysetHandle.generateNew(agreementParameters, identityTinkConfiguration),
            signing =
                KeysetHandle.generateNew(
                    Ed25519Parameters.create(Ed25519Parameters.Variant.NO_PREFIX),
                    identityTinkConfiguration,
                ),
        )
}
