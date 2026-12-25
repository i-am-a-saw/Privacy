package com.iamasaw.privacy.core.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Identifies a screen on the app's Navigation 3 back stack. Keys with arguments
 * carry the values the destination needs when the back stack is restored.
 */
sealed interface AppNavKey : NavKey {
    /** The root destination for a signed-in account with a completed profile. */
    @Serializable
    data object Home : AppNavKey

    /** Opens the list of contacts saved on this device. */
    @Serializable
    data object Contacts : AppNavKey

    /** Opens the screen for editing privacy choices on this installation. */
    @Serializable
    data object PrivacySettings : AppNavKey

    /** Opens the chat identified by [conversationId]. */
    @Serializable
    data class ChatKey(
        val conversationId: String,
    ) : AppNavKey

    /** Opens safety-number verification for the direct chat identified by [conversationId] */
    @Serializable
    data class SafetyNumber(
        val conversationId: String,
    ) : AppNavKey

    /** Opens the phone number screen to request a sign-in code. */
    @Serializable
    data object PhoneEntry : AppNavKey

    /**
     * Opens code verification for [phone]. [resendApEpochMillis] is the earliest
     * time a new code can be requested, in milliseconds since the Unix epoch.
     */
    @Serializable
    data class CodeEntry(
        val phone: String,
        val resendApEpochMillis: Long,
    ) : AppNavKey

    /** Opens profile creation for a signed-in account that still needs a profile. */
    @Serializable
    data object ProfileSetup : AppNavKey

    /** Opens the add-contact screen with [username] as its initial input. */
    @Serializable
    data class AddContact(
        val username: String = "",
    ) : AppNavKey

    /** Shows the signed-in user's QR code for sharing their username. */
    @Serializable
    data object MyQr : AppNavKey

    /** Opens the QR scanner to read a username for adding a contact. */
    @Serializable
    data object ScanQr : AppNavKey
}
