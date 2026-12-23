package com.iamasaw.privacy.core.crypto.keys.wrapping

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.KeyStoreException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

private const val ANDROID_KEYSTORE = "AndroidKeyStore"
private const val DEFAULT_WRAPPING_KEY_ALIAS = "privacy.identity.wrapping.v1"
private const val WRAPPING_KEY_BITS = 256

private val wrappingKeyLock = Any()

/**
 * Wraps private key bytes using a non-exportable AES key in Android Keystore.
 * The [alias] identifies the key across wrapper instances and app restarts.
 */
class AndroidKeystoreKeyWrapper(
    alias: String = DEFAULT_WRAPPING_KEY_ALIAS,
) : KeyWrapper by AesGcmKeyWrapper(AndroidWrappingKeySource(alias)::load)

/** Loads and lazily creates the Android Keystore wrapping key for [alias]. */
private class AndroidWrappingKeySource(
    private val alias: String,
) {
    /**
     * Returns the existing key or creates it when [createIfMissing] is true.
     * Serializes creation across wrapper instances in the app process.
     */
    fun load(createIfMissing: Boolean): SecretKey =
        synchronized(wrappingKeyLock) {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

            when {
                keyStore.containsAlias(alias) -> {
                    keyStore.getKey(alias, null) as? SecretKey
                        ?: throw KeyStoreException("Unexpected wrapping key entry")
                }

                createIfMissing -> {
                    generateKey()
                }

                else -> {
                    throw KeyStoreException("Wrapping key is missing")
                }
            }
        }

    /** Generates an AES-256 key restricted to encryption and decryption in GCM mode. */
    private fun generateKey(): SecretKey {
        val parameters =
            KeyGenParameterSpec
                .Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(WRAPPING_KEY_BITS)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(parameters)
        return generator.generateKey()
    }
}
