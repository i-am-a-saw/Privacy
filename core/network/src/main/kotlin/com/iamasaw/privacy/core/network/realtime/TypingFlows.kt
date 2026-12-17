package com.iamasaw.privacy.core.network.realtime

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transformLatest
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private val typingSendInterval = 2.seconds
private val typingTimeout = 3.seconds

/**
 * Emits the first typing signal immediately and drops signals within [interval] of the last emission.
 *
 * Reads elapsed time from [clock]. Each collection starts with a fresh interval.
 */
internal fun Flow<Unit>.throttleTyping(
    interval: Duration = typingSendInterval,
    clock: TimeSource = TimeSource.Monotonic,
): Flow<Unit> =
    flow {
        var lastEmission: TimeMark? = null

        collect {
            val previous = lastEmission
            if (previous == null || previous.elapsedNow() >= interval) {
                lastEmission = clock.markNow()
                emit(Unit)
            }
        }
    }

/**
 * Emits whether a typing signal arrived within [timeout].
 *
 * Starts at `false`. Each signal emits `true` and restarts the timer that clears it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun Flow<Unit>.typingVisibility(timeout: Duration = typingTimeout): Flow<Boolean> =
    transformLatest {
        emit(true)
        delay(timeout)
        emit(false)
    }.onStart {
        emit(false)
    }.distinctUntilChanged()
