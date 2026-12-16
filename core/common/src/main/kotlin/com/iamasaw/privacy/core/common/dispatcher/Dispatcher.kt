package com.iamasaw.privacy.core.common.dispatcher

import javax.inject.Qualifier

/** Selects a coroutine dispatcher binding by its [MessengerDispatchers] value. */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class Dispatcher(
    val dispatcher: MessengerDispatchers,
)

/** Identifies the coroutine dispatchers available for injection. */
enum class MessengerDispatchers {
    /** Selects the dispatcher for blocking I/O. */
    IO,

    /** Selects the dispatcher for CPU-bound work. */
    DEFAULT,
}
