package com.iamasaw.privacy.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.iamasaw.privacy.core.model.PrivacyOption
import com.iamasaw.privacy.core.model.PrivacySettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val SIGN_OUT_PENDING = booleanPreferencesKey("sign_out_pending")
private val SHARE_READ_RECEIPTS = booleanPreferencesKey("privacy_share_read_receipts")
private val SHARE_TYPING = booleanPreferencesKey("privacy_share_typing")
private val SHARE_PRESENCE = booleanPreferencesKey("privacy_share_presence")
private val SHOW_NOTIFICATION_PREVIEWS = booleanPreferencesKey("privacy_show_notification_previews")

private val IDENTITY_OWNER = stringPreferencesKey("identity_owner_v1")
private val IDENTITY_AGREEMENT = byteArrayPreferencesKey("identity_agreement_v1")
private val IDENTITY_SIGNING = byteArrayPreferencesKey("identity_signing_v1")

/** Contains the two encrypted private keysets saved for the current account. */
data class WrappedIdentityKeys(
    val agreement: ByteArray,
    val signing: ByteArray,
)

/**
 * Stores privacy choices, wrapped identity keysets, and the pending sign-out marker.
 * Signing out clears account data and preserves the marker until cleanup finishes.
 */
class DevicePreferences(
    private val store: DataStore<Preferences>,
) {
    /** Observes stored privacy choices, using the app defaults for missing keys. */
    val privacySettings: Flow<PrivacySettings> =
        store.data
            .map { preferences ->
                val defaults = PrivacySettings()

                PrivacySettings(
                    shareReadReceipts = preferences[SHARE_READ_RECEIPTS] ?: defaults.shareReadReceipts,
                    shareTyping = preferences[SHARE_TYPING] ?: defaults.shareTyping,
                    sharePresence = preferences[SHARE_PRESENCE] ?: defaults.sharePresence,
                    showNotificationPreviews =
                        preferences[SHOW_NOTIFICATION_PREVIEWS] ?: defaults.showNotificationPreviews,
                )
            }.distinctUntilChanged()

    /** Saves [enabled] for [option] in one edit while account cleanup is idle. */
    suspend fun setPrivacyOption(
        option: PrivacyOption,
        enabled: Boolean,
    ) {
        val key =
            when (option) {
                PrivacyOption.READ_RECEIPTS -> SHARE_READ_RECEIPTS
                PrivacyOption.TYPING -> SHARE_TYPING
                PrivacyOption.PRESENCE -> SHARE_PRESENCE
                PrivacyOption.NOTIFICATION_PREVIEWS -> SHOW_NOTIFICATION_PREVIEWS
            }

        store.edit { preferences ->
            check(preferences[SIGN_OUT_PENDING] != true) { "Sign-out it in progress" }
            preferences[key] = enabled
        }
    }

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

    /**
     * Loads the wrapped keysets for [userId].
     * Returns null when the device has no saved identity and rejects incomplete or mismatched records.
     */
    suspend fun loadWrappedIdentityKeys(userId: String): WrappedIdentityKeys? {
        val preferences = store.data.first()
        check(preferences[SIGN_OUT_PENDING] != true) { "Sign-out is in progress" }

        val owner = preferences[IDENTITY_OWNER]
        val agreement = preferences[IDENTITY_AGREEMENT]
        val signing = preferences[IDENTITY_SIGNING]

        if (owner == null && agreement == null && signing == null) {
            return null
        }

        check(owner == userId) { "Stored identity belongs to a different account" }
        return WrappedIdentityKeys(
            agreement = checkNotNull(agreement) { "Stored agreement keyset is missing" },
            signing = checkNotNull(signing) { "Stored signing keyset is missing" },
        )
    }

    /** Saves [keys] for [userId] together in one edit while sign-out is idle. */
    suspend fun saveWrappedIdentityKeys(
        userId: String,
        keys: WrappedIdentityKeys,
    ) {
        store.edit { preferences ->
            check(preferences[SIGN_OUT_PENDING] != true) { "Sign-out is in progress" }
            check(preferences[IDENTITY_OWNER] == null) { "An identity is already stored" }

            preferences[IDENTITY_OWNER] = userId
            preferences[IDENTITY_AGREEMENT] = keys.agreement
            preferences[IDENTITY_SIGNING] = keys.signing
        }
    }
}
