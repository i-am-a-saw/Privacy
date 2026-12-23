package com.iamasaw.privacy.core.crypto

import com.iamasaw.privacy.core.crypto.cipher.MessageCipher
import com.iamasaw.privacy.core.crypto.cipher.NoOpCipher
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotSame
import org.junit.Test

/** Verifies byte preservation and buffer ownership for the legacy cipher. */
class NoOpCipherTest {
    private val cipher: MessageCipher = NoOpCipher()

    /** Checks that encoding returns an independent copy of the input. */
    @Test
    fun `encrypt preserves bytes without sharing the input buffer`() =
        runBlocking {
            val input = "Hello".encodeToByteArray()
            val result = cipher.encrypt(input)

            assertArrayEquals(input, result)
            assertNotSame(input, result)

            result[0] = 0
            assertArrayEquals("Hello".encodeToByteArray(), input)
        }

    /** Checks that decoding returns an independent copy of the payload. */
    @Test
    fun `decrypt preserves bytes without sharing the input buffer`() =
        runBlocking {
            val input = "Hello".encodeToByteArray()
            val result = cipher.decrypt(input)

            assertArrayEquals(input, result)
            assertNotSame(input, result)

            result[0] = 0
            assertArrayEquals("Hello".encodeToByteArray(), input)
        }
}
