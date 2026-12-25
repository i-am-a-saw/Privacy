package com.iamasaw.privacy.core.crypto.keys.identity

import com.iamasaw.privacy.core.model.UserId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Verifies that the Phase A safety number identifies the same pair on both phones. */
class SafetyNumberCalculatorTest {
    private val alice = UserId("00000000-0000-0000-0000-000000000001")
    private val bob = UserId("00000000-0000-0000-0000-000000000002")
    private val aliceKeys = IdentityPublicKeys(ByteArray(32) { 1 }, ByteArray(32) { 2 })
    private val bobKeys = IdentityPublicKeys(ByteArray(32) { 3 }, ByteArray(32) { 4 })

    /** Locks the encoding, full fingerprint, and 60-digit display to the Phase A test vector. */
    @Test
    fun knownPublicKeysMatchTheTestVector() {
        val result = SafetyNumberCalculator.calculate(alice, aliceKeys, bob, bobKeys)

        assertEquals("15ab23120487a7702ac83e8483eee908b3c273440f02edf053485bdabd910160", result.fingerprint)
        assertEquals("562864249410829194083238657000532665591342692093266976899424", result.digits)
    }

    /** Ensures both participants calculate the same output with their local identity first. */
    @Test
    fun swappingParticipantsKeepsTheSameSafetyNumber() {
        val fromAlice = SafetyNumberCalculator.calculate(alice, aliceKeys, bob, bobKeys)
        val fromBob = SafetyNumberCalculator.calculate(bob, bobKeys, alice, aliceKeys)

        assertEquals(fromAlice, fromBob)
    }

    /** Confirms that changing either key in either account changes the full fingerprint. */
    @Test
    fun everyPublicKeyContributesToTheFingerprint() {
        val original = SafetyNumberCalculator.calculate(alice, aliceKeys, bob, bobKeys)
        val replacement = ByteArray(32) { 5 }
        val differentPairs =
            listOf(
                aliceKeys.copy(agreement = replacement) to bobKeys,
                aliceKeys.copy(signing = replacement) to bobKeys,
                aliceKeys to bobKeys.copy(agreement = replacement),
                aliceKeys to bobKeys.copy(signing = replacement),
            )

        differentPairs.forEach { (ownerKeys, peerKeys) ->
            val result = SafetyNumberCalculator.calculate(alice, ownerKeys, bob, peerKeys)
            assertNotEquals(original.fingerprint, result.fingerprint)
        }
    }
}
