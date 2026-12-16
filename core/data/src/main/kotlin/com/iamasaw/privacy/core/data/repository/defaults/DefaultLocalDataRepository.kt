package com.iamasaw.privacy.core.data.repository.defaults

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.mapper.runCatchingApp
import com.iamasaw.privacy.core.data.repository.LocalDataRepository
import com.iamasaw.privacy.core.database.MessengerDatabase
import com.iamasaw.privacy.core.datastore.DevicePreferences
import javax.inject.Inject
import javax.inject.Singleton

/** Clears Room data and user preferences, with a DataStore marker to recover interrupted sign-outs. */
@Singleton
class DefaultLocalDataRepository
    @Inject
    constructor(
        private val database: MessengerDatabase,
        private val preferences: DevicePreferences,
    ) : LocalDataRepository {
        /** Reads the pending sign-out marker from device preferences. */
        override suspend fun isSignOutPending(): AppResult<Boolean> =
            runCatchingApp {
                preferences.isSignOutPending()
            }

        /** Writes the pending sign-out marker to device preferences. */
        override suspend fun beginSignOut(): AppResult<Unit> =
            runCatchingApp {
                preferences.beginSignOut()
            }

        /** Clears all Room tables and user preferences while retaining the pending sign-out marker. */
        override suspend fun clearUserData(): AppResult<Unit> =
            runCatchingApp {
                database.clearAllTables()
                preferences.clearUserPreferences()
            }

        /** Removes the pending sign-out marker from device preferences. */
        override suspend fun completeSignOut(): AppResult<Unit> =
            runCatchingApp {
                preferences.completeSignOut()
            }
    }
