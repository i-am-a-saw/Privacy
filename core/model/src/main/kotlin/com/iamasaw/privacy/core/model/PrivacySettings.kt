package com.iamasaw.privacy.core.model

/** Identifies a setting that the user can change independently. */
enum class PrivacyOption {
    /** Controls whether this device sends read receipts for incoming messages. */
    READ_RECEIPTS,

    /** Controls whether this device broadcasts typing activity */
    TYPING,

    /** Controls whether this device publishes Presence in the open chat. */
    PRESENCE,

    /** Controls whether newly posted notifications include message preview. */
    NOTIFICATION_PREVIEWS,
}

/**
 * Holds this installation's privacy choices for the signed-in account.
 *
 * Receipt, typing, and Presence choices govern what this device shares. Notification previews
 * govern what this device displays.
 */
data class PrivacySettings(
    val shareReadReceipts: Boolean = true,
    val shareTyping: Boolean = true,
    val sharePresence: Boolean = true,
    val showNotificationPreviews: Boolean = false,
) {
    /** Provides a restricted snapshot while stored choices are unavailable. */
    companion object {
        val AllOff =
            PrivacySettings(
                shareReadReceipts = false,
                shareTyping = false,
                sharePresence = false,
                showNotificationPreviews = false,
            )
    }
}
