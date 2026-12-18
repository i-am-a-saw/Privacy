package com.iamasaw.privacy.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.iamasaw.privacy.core.model.PrivacyOption
import com.iamasaw.privacy.core.model.PrivacySettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DevicePreferencesTest {
    @get:Rule
    val directory = TemporaryFolder()

    @Test
    fun freshPreferencesHaveNoPendingCleanup() =
        runTest {
            val preferences = DevicePreferences(createStore(backgroundScope))

            assertFalse(preferences.isSignOutPending())
        }

    @Test
    fun clearingPreferencesKeepsMarkerUntilCompletion() =
        runTest {
            val store = createStore(backgroundScope)
            val usernameKey = stringPreferencesKey("username")
            val preferences = DevicePreferences(store)

            store.edit { it[usernameKey] = "alice" }

            preferences.beginSignOut()
            preferences.clearUserPreferences()

            assertTrue(preferences.isSignOutPending())
            assertNull(store.data.first()[usernameKey])

            preferences.completeSignOut()

            assertFalse(preferences.isSignOutPending())
            assertTrue(
                store.data
                    .first()
                    .asMap()
                    .isEmpty(),
            )
        }

    /** Verifies independent choices, persistence after reopening DataStore, and sign-out cleanup. */
    @Test
    fun privacyChoicesPersistAndResetDuringSignOut() =
        runTest {
            val storeJob = Job(backgroundScope.coroutineContext[Job])
            val storeScope = CoroutineScope(backgroundScope.coroutineContext + storeJob)
            val preferences = DevicePreferences(createStore(storeScope))
            val defaults = PrivacySettings()
            var expected = defaults

            assertEquals(defaults, preferences.privacySettings.first())

            preferences.setPrivacyOption(PrivacyOption.READ_RECEIPTS, false)
            expected = expected.copy(shareReadReceipts = false)
            assertEquals(expected, preferences.privacySettings.first())

            preferences.setPrivacyOption(PrivacyOption.TYPING, false)
            expected = expected.copy(shareTyping = false)
            assertEquals(expected, preferences.privacySettings.first())

            preferences.setPrivacyOption(PrivacyOption.PRESENCE, false)
            expected = expected.copy(sharePresence = false)
            assertEquals(expected, preferences.privacySettings.first())

            preferences.setPrivacyOption(PrivacyOption.NOTIFICATION_PREVIEWS, true)
            expected = expected.copy(showNotificationPreviews = true)
            assertEquals(expected, preferences.privacySettings.first())

            storeJob.cancelAndJoin()
            val restored = DevicePreferences(createStore(backgroundScope))
            assertEquals(expected, restored.privacySettings.first())

            restored.beginSignOut()
            restored.clearUserPreferences()

            assertEquals(defaults, restored.privacySettings.first())
            assertTrue(restored.isSignOutPending())
        }

    private fun createStore(scope: CoroutineScope): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = {
                File(directory.root, "test.preferences_pb")
            },
        )
}
