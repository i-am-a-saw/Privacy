package com.iamasaw.privacy.core.data.repository.defaults

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.mapper.runCatchingApp
import com.iamasaw.privacy.core.data.repository.CurrentChatUser
import com.iamasaw.privacy.core.data.repository.PrivacySettingsRepository
import com.iamasaw.privacy.core.data.repository.ReadReceiptGate
import com.iamasaw.privacy.core.database.MessengerDatabase
import com.iamasaw.privacy.core.database.entity.IncomingReceiptStateEntity.Companion.DELIVERED_LEVEL
import com.iamasaw.privacy.core.database.entity.IncomingReceiptStateEntity.Companion.READ_LEVEL
import com.iamasaw.privacy.core.datastore.DevicePreferences
import com.iamasaw.privacy.core.model.PrivacyOption
import com.iamasaw.privacy.core.model.PrivacySettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.sync.withLock
import kotlinx.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/** Stores privacy choices in DataStore and clears unsent reads when read sharing is disabled. */
@Singleton
class DefaultPrivacySettingsRepository
    @Inject
    internal constructor(
        private val preferences: DevicePreferences,
        database: MessengerDatabase,
        private val currentUser: CurrentChatUser,
        private val readReceiptGate: ReadReceiptGate,
    ) : PrivacySettingsRepository {
        private val receipts = database.incomingReceiptStateDao()

        /** Uses restricted choices during a storage I/O failure and retries the read. */
        override val settings: Flow<PrivacySettings> =
            preferences.privacySettings
                .retryWhen { cause, _ ->
                    if (cause !is IOException) return@retryWhen false

                    emit(PrivacySettings.AllOff)
                    delay(1.seconds)
                    true
                }

        /**
         * Persists [option] for the current account.
         *
         * Disabling read sharing discards pending reads before the new choice is published.
         */
        override suspend fun set(
            option: PrivacyOption,
            enabled: Boolean,
        ): AppResult<Unit> =
            runCatchingApp {
                val owner = currentUser.requireId()

                if (option == PrivacyOption.READ_RECEIPTS) {
                    readReceiptGate.mutex.withLock {
                        currentUser.check(owner)
                        if (!enabled) {
                            receipts.discardPendingReads(
                                owner.value,
                                READ_LEVEL,
                                DELIVERED_LEVEL,
                            )
                        }
                        preferences.setPrivacyOption(option, enabled)
                    }
                } else {
                    preferences.setPrivacyOption(option, enabled)
                }
            }
    }
