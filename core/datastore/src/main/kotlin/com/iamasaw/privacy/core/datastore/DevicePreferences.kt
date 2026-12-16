package com.iamasaw.privacy.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first

private val SIGN_OUT_PENDING = booleanPreferencesKey("sign_out_pending")

/**
 * Stores device preferences and tracks whether sign-out still needs to finish.
 * Before cleanup, the app saves a pending flag. If sign-out is interrupted,
 * startup reads that flag and retries the operation.
 */
class DevicePreferences(
    private val store: DataStore<Preferences>,
) {
    /** Returns true when sign-out is marked pending. A missing flag counts as false. */
    suspend fun isSignOutPending(): Boolean = store.data.first()[SIGN_OUT_PENDING] ?: false

    /** Saves the pending flag before the app starts clearing the user's local data. */
    suspend fun beginSignOut() {
        store.edit { preferences ->
            preferences[SIGN_OUT_PENDING] = true
        }
    }

    /**
     * Clears the stored preferences and preserves the pending flag if it was
     * already set. Both happen in the same DataStore edit, so the app can
     * still resume sign-out if it closes after this step.
     */
    suspend fun clearUserPreferences() {
        store.edit { preferences ->
            val pending = preferences[SIGN_OUT_PENDING] == true

            preferences.clear()

            if (pending) {
                preferences[SIGN_OUT_PENDING] = true
            }
        }
    }

    /** Removes the pending flag after local cleanup and session sign-out succeed. */
    suspend fun completeSignOut() {
        store.edit { preferences ->
            preferences.remove(SIGN_OUT_PENDING)
        }
    }
}
