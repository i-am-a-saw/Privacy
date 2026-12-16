package com.iamasaw.privacy.core.common.result

import com.iamasaw.privacy.core.common.error.AppError

/** The outcome of an app operation, either a [Success] value or a [Failure] with an [AppError]. */
sealed interface AppResult<out T> {
    /** A successful operation carrying its result in [value]. */
    data class Success<T>(
        val value: T,
    ) : AppResult<T>

    /** A failed operation carrying the [error] that describes the failure. */
    data class Failure(
        val error: AppError,
    ) : AppResult<Nothing>
}
