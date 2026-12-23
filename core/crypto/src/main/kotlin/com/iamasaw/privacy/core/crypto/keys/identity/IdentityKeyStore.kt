package com.iamasaw.privacy.core.crypto.keys.identity

import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.TinkProtoKeysetFormat
import com.iamasaw.privacy.core.crypto.keys.wrapping.KeyWrapper
import com.iamasaw.privacy.core.datastore.DevicePreferences
import com.iamasaw.privacy.core.datastore.WrappedIdentityKeys
import javax.inject.Inject

/** Holds the receiving and signing keysets for one account in memory. */
internal data class IdentityKeysets(
    val agreement: KeysetHandle,
    val signing: KeysetHandle,
)

/** Reads and writes the account's private Tink keysets through [KeyWrapper] */
internal class IdentityKeyStore
    @Inject
    constructor(
        private val preferences: DevicePreferences,
        private val wrapper: KeyWrapper,
    ) {
        /** Restores both keysets for [userId], or returns null before the first save. */
        suspend fun load(userId: String): IdentityKeysets? =
            preferences.loadWrappedIdentityKeys(userId)?.let { keys ->
                IdentityKeysets(
                    agreement = unwrap(keys.agreement, context(userId, "agreement")),
                    signing = unwrap(keys.signing, context(userId, "signing")),
                )
            }

        /** Wraps both [keysets] before committing them for [userId]. */
        suspend fun save(
            userId: String,
            keysets: IdentityKeysets,
        ) {
            val wrapped =
                WrappedIdentityKeys(
                    agreement = wrap(keysets.agreement, context(userId, "agreement")),
                    signing = wrap(keysets.signing, context(userId, "signing")),
                )

            preferences.saveWrappedIdentityKeys(userId, wrapped)
        }

        /** Serializes [keyset] in memory, wraps it, and clears the temporary byte array. */
        private fun wrap(
            keyset: KeysetHandle,
            context: ByteArray,
        ): ByteArray {
            val bytes =
                TinkProtoKeysetFormat.serializeKeyset(
                    keyset,
                    InsecureSecretKeyAccess.get(),
                    identityTinkConfiguration,
                )

            return try {
                wrapper.wrap(bytes, context)
            } finally {
                bytes.fill(0)
            }
        }

        /** Authenticates [wrapped] with [context] and restores its Tink keyset. */
        private fun unwrap(
            wrapped: ByteArray,
            context: ByteArray,
        ): KeysetHandle {
            val bytes = wrapper.unwrap(wrapped, context)

            return try {
                TinkProtoKeysetFormat.parseKeyset(
                    bytes,
                    InsecureSecretKeyAccess.get(),
                    identityTinkConfiguration,
                )
            } finally {
                bytes.fill(0)
            }
        }

        /** Binds a blob to [userId] and its key [purpose] in the wrapping format. */
        private fun context(
            userId: String,
            purpose: String,
        ): ByteArray = "privacy:identity:v1:$userId:$purpose".encodeToByteArray()
    }
