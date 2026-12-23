package com.iamasaw.privacy.core.crypto.keys.wrapping

import java.security.GeneralSecurityException

/** Protects private key bytes for local storage and restores them for use by the caller. */
interface KeyWrapper {
    /**
     * Encrypts [privateKey] and authenticates [associatedData].
     * Returns the bytes to persist. The caller must supply the same associated data when unwrapping.
     *
     * @throws IllegalArgumentException if either input is empty.
     * @throws GeneralSecurityException if the cryptographic operation fails.
     */
    fun wrap(
        privateKey: ByteArray,
        associatedData: ByteArray,
    ): ByteArray

    /**
     * Restores [wrappedKey] after authenticating it with [associatedData].
     *
     * @throws IllegalArgumentException if the blob is malformed or the associated data is empty
     * @throws GeneralSecurityException if the wrapping key is unavailable or authentication fails.
     */
    fun unwrap(
        wrappedKey: ByteArray,
        associatedData: ByteArray,
    ): ByteArray
}
