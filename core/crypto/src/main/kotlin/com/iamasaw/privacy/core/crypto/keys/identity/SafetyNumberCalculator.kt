package com.iamasaw.privacy.core.crypto.keys.identity

import com.iamasaw.privacy.core.model.SafetyNumber
import com.iamasaw.privacy.core.model.UserId
import java.math.BigInteger
import java.security.MessageDigest
import java.util.UUID

private const val PUBLIC_KEY_BYTES = 32
private const val DISPLAY_DIGITS = 60
private const val FINGERPRINT_LENGTH = 64
private const val HEX_RADIX = 16
private val DISPLAY_MODULUS = BigInteger.TEN.pow(DISPLAY_DIGITS)
private val SAFETY_NUMBER_DOMAIN = "privacy:safety-number:a1-v1\u0000".encodeToByteArray()

/**
 * Derives the Phase A safety number from the public identities of two chat participants.
 */
object SafetyNumberCalculator {
    /**
     * Hashes both accounts and key pairs in UUID order so either participant gets the same result.
     */
    fun calculate(
        ownerId: UserId,
        ownerKeys: IdentityPublicKeys,
        peerId: UserId,
        peerKeys: IdentityPublicKeys,
    ): SafetyNumber {
        val ownerUuid = UUID.fromString(ownerId.value).toString()
        val peerUuid = UUID.fromString(peerId.value).toString()
        require(ownerUuid != peerUuid) { "Safety number requires two identities" }

        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(SAFETY_NUMBER_DOMAIN)

        listOf(ownerUuid to ownerKeys, peerUuid to peerKeys)
            .sortedBy { it.first }
            .forEach { (id, keys) ->
                require(keys.agreement.size == PUBLIC_KEY_BYTES)
                require(keys.signing.size == PUBLIC_KEY_BYTES)
                digest.update(id.encodeToByteArray())
                digest.update(keys.agreement)
                digest.update(keys.signing)
            }

        val number = BigInteger(1, digest.digest())

        return SafetyNumber(
            digits = number.mod(DISPLAY_MODULUS).toString().padStart(DISPLAY_DIGITS, '0'),
            fingerprint = number.toString(HEX_RADIX).padStart(FINGERPRINT_LENGTH, '0'),
        )
    }
}
