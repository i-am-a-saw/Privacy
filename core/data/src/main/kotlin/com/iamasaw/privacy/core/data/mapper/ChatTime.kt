package com.iamasaw.privacy.core.data.mapper

import java.time.Instant

private const val MICROS_PER_SECOND = 1_000_000L
private const val NANOS_PER_MICRO = 1_000L

/** Converts this instant to epoch microseconds, dropping sub-microsecond precision. */
internal fun Instant.toEpochMicros(): Long =
    Math.addExact(
        Math.multiplyExact(epochSecond, MICROS_PER_SECOND),
        nano / NANOS_PER_MICRO,
    )

/** Interprets this value as Instant, including values before the epoch. */
internal fun Long.toInstantFromMicros(): Instant =
    Instant.ofEpochSecond(
        Math.floorDiv(this, MICROS_PER_SECOND),
        Math.floorMod(this, MICROS_PER_SECOND) * NANOS_PER_MICRO,
    )

/** Returns a timestamp at least [now] and strictly after [previous] when a previous value exists. */
internal fun nextOutgoingMicros(
    now: Long,
    previous: Long?,
): Long =
    if (previous == null) {
        now
    } else {
        maxOf(now, Math.addExact(previous, 1L))
    }
