package com.iamasaw.privacy.core.testing.time

import com.iamasaw.privacy.core.common.time.Clock
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.toJavaDuration

/** A [Clock] with a fixed starting instant that tests can advance or replace. */
class TestClock(
    private var current: Instant = Instant.parse("2026-01-01T00:00:00Z"),
) : Clock {
    /** Returns the instant currently stored by this test clock. */
    override fun now(): Instant = current

    /** Adds [duration] to the stored instant. The next [now] call returns the updated time. */
    fun advanceBy(duration: Duration) {
        current = current.plus(duration.toJavaDuration())
    }

    /** Sets the time returned by [now] to [instant]. */
    fun setTo(instant: Instant) {
        current = instant
    }
}
