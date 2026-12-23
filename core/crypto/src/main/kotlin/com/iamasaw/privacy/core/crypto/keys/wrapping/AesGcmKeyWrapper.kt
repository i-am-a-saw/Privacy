package com.iamasaw.privacy.core.crypto.keys.wrapping

import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val FORMAT_VERSION: Byte = 1
private const val VERSION_BYTES = 1
private const val IV_BYTES = 12
private const val TAG_BITS = 128
private const val TAG_BYTES = TAG_BITS / Byte.SIZE_BITS
private const val PREFIX_BYTES = VERSION_BYTES + IV_BYTES
private const val MIN_WRAPPED_BYTES = PREFIX_BYTES + TAG_BYTES + 1

/**
 * Encodes wrapped keys as a version byte, a GCM IV, and authenticated ciphertext.
 * [loadKey] may create a key for wrapping and must not load an existing key for unwrapping.
 */
internal class AesGcmKeyWrapper(
    private val loadKey: (createIfMissing: Boolean) -> SecretKey,
) : KeyWrapper {
    /** Wraps [privateKey] with a fresh IV, and binds the result to [associatedData]. */
    override fun wrap(
        privateKey: ByteArray,
        associatedData: ByteArray,
    ): ByteArray {
        require(privateKey.isNotEmpty()) { "Private key bytes are empty" }
        require(associatedData.isNotEmpty()) { "Wrapping context is empty" }

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, loadKey(true))
        val iv = cipher.iv
        check(iv.size == IV_BYTES) { "Unexpected GCM IV length" }

        val version = byteArrayOf(FORMAT_VERSION)
        cipher.updateAAD(version + associatedData)
        val cipherText = cipher.doFinal(privateKey)

        return version + iv + cipherText
    }

    /** Parses [wrappedKey] and authenticates its contents and [associatedData] before returning the key. */
    override fun unwrap(
        wrappedKey: ByteArray,
        associatedData: ByteArray,
    ): ByteArray {
        require(associatedData.isNotEmpty()) { "Wrapping context is empty" }
        require(wrappedKey.size >= MIN_WRAPPED_BYTES) { "Wrapper key is too short" }
        require(wrappedKey[0] == FORMAT_VERSION) { "Unsupported wrapped key version" }

        val parameters = GCMParameterSpec(TAG_BITS, wrappedKey, VERSION_BYTES, IV_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, loadKey(false), parameters)
        cipher.updateAAD(byteArrayOf(FORMAT_VERSION) + associatedData)

        return cipher.doFinal(wrappedKey, PREFIX_BYTES, wrappedKey.size - PREFIX_BYTES)
    }
}
