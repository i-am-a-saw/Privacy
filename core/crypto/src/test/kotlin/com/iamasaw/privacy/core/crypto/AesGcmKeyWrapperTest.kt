package com.iamasaw.privacy.core.crypto

import com.iamasaw.privacy.core.crypto.keys.wrapping.AesGcmKeyWrapper
import com.iamasaw.privacy.core.crypto.keys.wrapping.KeyWrapper
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import javax.crypto.AEADBadTagException
import javax.crypto.KeyGenerator

/** Verifies the wrapping format using a test-only AES key from the JVM provider. */
class AesGcmKeyWrapperTest {
    private val privateKey = "test-private-key".encodeToByteArray()
    private val context = "alice:receiving".encodeToByteArray()
    private val testKey = KeyGenerator.getInstance("AES").generateKey()
    private val keyRequests = mutableListOf<Boolean>()
    private val wrapper: KeyWrapper =
        AesGcmKeyWrapper { createIfMissing ->
            keyRequests.add(createIfMissing)
            testKey
        }

    /** Verifies the round trip and checks that unwrapping requests an existing key. */
    @Test
    fun roundTripUsesExistingKeyForUnwrap() {
        val wrapped = wrapper.wrap(privateKey, context)

        assertArrayEquals(privateKey, wrapper.unwrap(wrapped, context))
        assertEquals(listOf(true, false), keyRequests)
    }

    /** Verifies that changing an authenticated byte prevents key recovery. */
    @Test
    fun changedBlobFailsAuthentication() {
        val wrapped = wrapper.wrap(privateKey, context)
        wrapped[wrapped.lastIndex] = (wrapped.last().toInt() xor 1).toByte()

        assertThrows(AEADBadTagException::class.java) {
            wrapper.unwrap(wrapped, context)
        }
    }

    /** Verifies that a blob cannot be opened with a different key purpose. */
    @Test
    fun differentContextFailsAuthentication() {
        val wrapped = wrapper.wrap(privateKey, context)
        val signingContext = "alice:signing".encodeToByteArray()

        assertThrows(AEADBadTagException::class.java) {
            wrapper.unwrap(wrapped, signingContext)
        }
    }

    /** Verifies that invalid lengths and versions are rejected before opening the key source. */
    @Test
    fun malformedBlobDoesNotRequestAKey() {
        val unknownVersion = wrapper.wrap(privateKey, context)
        unknownVersion[0] = 0
        keyRequests.clear()

        assertThrows(IllegalArgumentException::class.java) {
            wrapper.unwrap(byteArrayOf(), context)
        }
        assertThrows(IllegalArgumentException::class.java) {
            wrapper.unwrap(unknownVersion, context)
        }
        assertEquals(emptyList<Boolean>(), keyRequests)
    }
}
