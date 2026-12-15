package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.common.error.AppError

/** The outcome of processing one pending message in the outbox. */
sealed interface SendPendingResult {
    /** The message was sent or no longer needs to be sent. */
    data object Complete : SendPendingResult

    /** The send attempt ended with [error] and should be retried. */
    data class Retry(
        val error: AppError,
    ) : SendPendingResult

    /** The sending ended with [error] and needs an explicit retry. */
    data class Failed(
        val error: AppError,
    ) : SendPendingResult
}

/** Returns whether HTTP [status] should stop automatic send retries. */
@Suppress("MagicNumber")
internal fun isPermanentSendStatus(status: Int): Boolean = status in 400..499 && status !in setOf(401, 408, 425, 429)
