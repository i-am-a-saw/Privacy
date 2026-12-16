package com.iamasaw.privacy.core.common.time

import java.time.Instant
import javax.inject.Inject

/** A source of the current instant that callers can replace in tests. */
interface Clock {
    /** Returns the current instant according to this clock. */
    fun now(): Instant
}

/** A [Clock] that reads the system clock. */
class DefaultClock
    @Inject
    constructor() : Clock {
        /** Returns the current instant from the system clock. */
        override fun now(): Instant = Instant.now()
    }
