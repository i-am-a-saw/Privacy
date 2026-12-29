package com.iamasaw.privacy.core.model

private const val MAX_PROGRESS_PERCENT = 100

enum class AttachmentKind {
    IMAGE,
    FILE,
    VOICE,
}

enum class AttachmentState {
    LOCAL,
    UPLOADING,
    UPLOADED,
    REMOTE,
    DOWNLOADING,
    AVAILABLE,
    FAILED,
}

/**
 * Describes one attachment and its transfer on this device.
 * [mimeType] describes the original media, and [sizeBytes] is its unencrypted size when known.
 * [progressPercent] is between 0 and 100. [storagePath] identifies the encrypted object.
 * [localPath] identifies an app-private file. [ciphertextSha256] holds a hex digest when known.
 * Image dimensions are in pixels, and [durationMillis] is for voice notes.
 */
data class Attachment(
    val messageId: MessageId,
    val kind: AttachmentKind,
    val state: AttachmentState,
    val mimeType: String,
    val sizeBytes: Long? = null,
    val progressPercent: Int = 0,
    val storagePath: String? = null,
    val localPath: String? = null,
    val ciphertextSha256: String? = null,
    val widthPx: Int? = null,
    val heightPx: Int? = null,
    val durationMillis: Long? = null,
) {
    init {
        require(progressPercent in 0..MAX_PROGRESS_PERCENT)
    }
}
