package com.iamasaw.privacy.core.crypto.attachment

import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.TinkProtoKeysetFormat
import com.google.crypto.tink.streamingaead.PredefinedStreamingAeadParameters
import com.google.crypto.tink.streamingaead.StreamingAeadConfig2026
import com.iamasaw.privacy.core.model.MessageId
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import javax.inject.Inject

private const val MAX_FILE_KEY_BYTES = 1_024

/**
 * Streams files through Tink with one fresh keyset per encryption and binds each file to its message.
 * Use app-private paths with an existing destination and call from an I/O dispatcher.
 */
class AttachmentCipher
    @Inject
    constructor() {
        private val configuration = StreamingAeadConfig2026.get()
        private val parameters = PredefinedStreamingAeadParameters.AES256_GCM_HKDF_1MB

        /**
         * Encrypts [source] into [destination] for [messageId] and returns its serialized keyset.
         * The caller must protect the returned bytes and clear them when finished.
         * Publishes the destination only after the encrypted stream closes successfully.
         */
        fun encrypt(
            source: Path,
            destination: Path,
            messageId: MessageId,
        ): ByteArray {
            requireDistinctPaths(source, destination)
            val context = associatedData(messageId)
            val keyset = KeysetHandle.generateNew(parameters, configuration)
            val cipher = keyset.getPrimitive(configuration, StreamingAead::class.java)
            val fileKey =
                TinkProtoKeysetFormat.serializeKeyset(
                    keyset,
                    InsecureSecretKeyAccess.get(),
                    configuration,
                )

            var published = false
            try {
                publishFile(destination) { temporary ->
                    Files.newInputStream(source).use { plaintext ->
                        Files.newOutputStream(temporary).use { output ->
                            cipher.newEncryptingStream(output, context).use { ciphertext ->
                                plaintext.copyTo(ciphertext)
                            }
                        }
                    }
                }
                published = true
                return fileKey
            } finally {
                if (!published) fileKey.fill(0)
            }
        }

        /**
         * Authenticates and decrypts [source] into [destination] for [messageId] using [fileKey].
         * Reads to EOF before publishing any output. An authentication failure preserves an existing destination.
         * The caller owns [fileKey] and is responsible for clearing it.
         */
        fun decrypt(
            source: Path,
            destination: Path,
            messageId: MessageId,
            fileKey: ByteArray,
        ) {
            requireDistinctPaths(source, destination)
            val context = associatedData(messageId)
            require(fileKey.size in 1..MAX_FILE_KEY_BYTES) { "Invalid attachment key length" }
            val keyset = TinkProtoKeysetFormat.parseKeyset(fileKey, InsecureSecretKeyAccess.get(), configuration)
            require(keyset.size() == 1 && keyset.primary.key.parameters == parameters) {
                "Unexpected attachment key parameters"
            }
            val cipher = keyset.getPrimitive(configuration, StreamingAead::class.java)

            publishFile(destination) { temporary ->
                Files.newInputStream(source).use { input ->
                    cipher.newDecryptingStream(input, context).use { plaintext ->
                        Files.newOutputStream(temporary).use { output ->
                            plaintext.copyTo(output)
                        }
                    }
                }
            }
        }

        /**
         * Encodes the format version and the [messageId] authenticated by the stream.
         */
        private fun associatedData(messageId: MessageId): ByteArray {
            require(messageId.value.isNotBlank()) { "Attachment message ID is required" }
            return "privacy:attachment:v1:${messageId.value}".encodeToByteArray()
        }

        /**
         * Rejects a [destination] that normalizes to the same path as [source]
         */
        private fun requireDistinctPaths(
            source: Path,
            destination: Path,
        ) {
            require(source.toAbsolutePath().normalize() != destination.toAbsolutePath().normalize()) {
                "Attachment source and destination must differ"
            }
        }

        /**
         * Writes through [write] to a sibling file, then atomically published it at [destination]
         */
        private fun publishFile(
            destination: Path,
            write: (Path) -> Unit,
        ) {
            val target = destination.toAbsolutePath().normalize()
            val temporary = Files.createTempFile(target.parent, ".attachment-", ".part")
            try {
                write(temporary)
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally {
                Files.deleteIfExists(temporary)
            }
        }
    }
