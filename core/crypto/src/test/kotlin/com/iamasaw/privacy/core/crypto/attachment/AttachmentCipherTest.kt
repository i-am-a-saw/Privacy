package com.iamasaw.privacy.core.crypto.attachment

import com.iamasaw.privacy.core.model.MessageId
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import kotlin.random.Random

private const val MULTI_SEGMENT_BYTES = 2 * 1_024 * 1_024 + 17

/** Exercises the attachment cipher across segment boundaries and authentication failures. */
class AttachmentCipherTest {
    /** Provides app-private file equivalents for the JVM tests. */
    @get:Rule
    val folder = TemporaryFolder()

    private val cipher = AttachmentCipher()
    private val messageId = MessageId("message-1")

    /** Confirms that all bytes survive encryption and decryption across multiple Tink segments. */
    @Test
    fun roundTripAcrossSegments() {
        val root = folder.root.toPath()
        val contents = Random(42).nextBytes(MULTI_SEGMENT_BYTES)
        val source = Files.write(root.resolve("source"), contents)
        val encrypted = root.resolve("encrypted")
        val restored = root.resolve("restored")

        val fileKey = cipher.encrypt(source, encrypted, messageId)
        try {
            cipher.decrypt(encrypted, restored, messageId, fileKey)
            assertArrayEquals(contents, Files.readAllBytes(restored))
        } finally {
            fileKey.fill(0)
        }
    }

    /** Confirms that a new keyset is generated even for the same source and message ID. */
    @Test
    fun eachEncryptionUsesAFreshKey() {
        val root = folder.root.toPath()
        val source = Files.write(root.resolve("source"), byteArrayOf(1, 2, 3))

        val firstKey = cipher.encrypt(source, root.resolve("first"), messageId)
        try {
            val secondKey = cipher.encrypt(source, root.resolve("second"), messageId)
            try {
                assertFalse(firstKey.contentEquals(secondKey))
                assertThrows(IOException::class.java) {
                    cipher.decrypt(root.resolve("first"), root.resolve("restored"), messageId, secondKey)
                }
            } finally {
                secondKey.fill(0)
            }
        } finally {
            firstKey.fill(0)
        }
    }

    /** Rejects a complete ciphertext when it is presented under a different message ID. */
    @Test
    fun differentMessageIdDoesNotPublishPlaintext() {
        val root = folder.root.toPath()
        val source = Files.write(root.resolve("source"), byteArrayOf(1, 2, 3))
        val encrypted = root.resolve("encrypted")
        val restored = root.resolve("restored")

        val fileKey = cipher.encrypt(source, encrypted, messageId)
        try {
            assertThrows(IOException::class.java) {
                cipher.decrypt(encrypted, restored, MessageId("message-2"), fileKey)
            }
            assertFalse(Files.exists(restored))
        } finally {
            fileKey.fill(0)
        }
    }

    /** Rejects a missing final byte and preserves the previous destination after a late failure. */
    @Test
    fun truncatedCiphertextPreservesDestination() {
        val root = folder.root.toPath()
        val source = Files.write(root.resolve("source"), ByteArray(MULTI_SEGMENT_BYTES))
        val encrypted = root.resolve("encrypted")
        val previous = byteArrayOf(4, 5, 6)
        val restored = Files.write(root.resolve("restored"), previous)

        val fileKey = cipher.encrypt(source, encrypted, messageId)
        try {
            FileChannel.open(encrypted, StandardOpenOption.WRITE).use { channel ->
                channel.truncate(channel.size() - 1L)
            }

            assertThrows(IOException::class.java) {
                cipher.decrypt(encrypted, restored, messageId, fileKey)
            }
            assertArrayEquals(previous, Files.readAllBytes(restored))
            Files.list(root).use { paths ->
                assertFalse(paths.anyMatch { it.fileName.toString().endsWith(".part") })
            }
        } finally {
            fileKey.fill(0)
        }
    }
}
