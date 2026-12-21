package com.iamasaw.privacy.core.data.repository.defaults

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.crypto.IDENTITY_KEY_ALGORITHM
import com.iamasaw.privacy.core.crypto.IdentityKeyManager
import com.iamasaw.privacy.core.data.mapper.runCatchingApp
import com.iamasaw.privacy.core.data.repository.KeyRepository
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.dto.IdentityKeyInsertDto
import com.iamasaw.privacy.core.network.identity.IdentityKeyRemoteDataSource
import javax.inject.Inject

/** Publishes raw public keys after the local private identity has been saved. */
class DefaultKeyRepository
    @Inject
    constructor(
        private val manager: IdentityKeyManager,
        private val remote: IdentityKeyRemoteDataSource,
    ) : KeyRepository {
        /** Loads or creates the local identity for [userId], then publishes its public keys. */
        override suspend fun ensurePublished(userId: UserId): AppResult<Unit> =
            runCatchingApp {
                val keys = manager.getOrCreatePublicKeys(userId.value)

                remote.publish(
                    IdentityKeyInsertDto(
                        userId.value,
                        keys.agreement,
                        keys.signing,
                        IDENTITY_KEY_ALGORITHM,
                    ),
                )
            }
    }
