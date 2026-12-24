package com.iamasaw.privacy.core.crypto.keys.identity

import com.google.crypto.tink.AccessesPartialKey
import com.google.crypto.tink.Configuration
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.hybrid.HpkeParameters
import com.google.crypto.tink.hybrid.HpkePublicKey
import com.google.crypto.tink.hybrid.HybridConfig
import com.google.crypto.tink.signature.Ed25519Parameters
import com.google.crypto.tink.signature.Ed25519PublicKey
import com.google.crypto.tink.signature.SignatureConfig
import com.iamasaw.privacy.core.common.dispatcher.Dispatcher
import com.iamasaw.privacy.core.common.dispatcher.MessengerDispatchers
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Identifies the Phase A combination of HPKE receiving keys and Ed25519 signing keys. */
const val IDENTITY_KEY_ALGORITHM = "a1-v1"

/** Registers the Tink key types used to generate and restore identity keys. */
internal val identityTinkConfiguration: Configuration by lazy {
    HybridConfig.register()
    SignatureConfig.register()
    RegistryConfiguration.get()
}

/**
 * Defines the HPKE parameters shared by Phase A receiving keys and the message cipher.
 */
internal val agreementParameters =
    HpkeParameters
        .builder()
        .setKemId(HpkeParameters.KemId.DHKEM_X25519_HKDF_SHA256)
        .setKdfId(HpkeParameters.KdfId.HKDF_SHA256)
        .setAeadId(HpkeParameters.AeadId.AES_256_GCM)
        .setVariant(HpkeParameters.Variant.NO_PREFIX)
        .build()

/** Holds the raw X25519 receiving key and Ed25519 verification key for publication. */
data class IdentityPublicKeys(
    val agreement: ByteArray,
    val signing: ByteArray,
)

/** Creates or restores the device identity before releasing its public keys for publication. */
@Singleton
class IdentityKeyManager
    @Inject
    internal constructor(
        private val store: IdentityKeyStore,
        @Dispatcher(MessengerDispatchers.IO) private val ioDispatcher: CoroutineDispatcher,
    ) {
        private val mutex = Mutex()

        /** Returns the public keys for [userId], saving a new private identity id needed. */
        suspend fun getOrCreatePublicKeys(userId: String): IdentityPublicKeys =
            withContext(ioDispatcher) {
                mutex.withLock {
                    val existing = store.load(userId)
                    val keysets = existing ?: generate().also { store.save(userId, it) }
                    publicKeys(keysets)
                }
            }

        /**
         * Returns the public keys already saved for [userId], or null before identity creation.
         */
        suspend fun getSavedPublicKeys(userId: String): IdentityPublicKeys? =
            withContext(ioDispatcher) {
                mutex.withLock {
                    store.load(userId)?.let { publicKeys(it) }
                }
            }

        /** Generates one HPKE receiving keyset and one Ed25519 signing keyset. */
        private fun generate(): IdentityKeysets =
            IdentityKeysets(
                agreement = KeysetHandle.generateNew(agreementParameters, identityTinkConfiguration),
                signing =
                    KeysetHandle.generateNew(
                        Ed25519Parameters.create(Ed25519Parameters.Variant.NO_PREFIX),
                        identityTinkConfiguration,
                    ),
            )

        /** Extracts the public key bytes from the primary keys in [keysets]. */
        @AccessesPartialKey
        private fun publicKeys(keysets: IdentityKeysets): IdentityPublicKeys {
            val agreement = keysets.agreement.publicKeysetHandle.primary.key as HpkePublicKey
            val signing = keysets.signing.publicKeysetHandle.primary.key as Ed25519PublicKey

            return IdentityPublicKeys(
                agreement = agreement.publicKeyBytes.toByteArray(),
                signing = signing.publicKeyBytes.toByteArray(),
            )
        }
    }
