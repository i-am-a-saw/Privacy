package com.iamasaw.privacy.core.network.realtime

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Verifies typing throttling and expiry without waiting for real time to pass. */
@OptIn(ExperimentalCoroutinesApi::class)
class TypingFlowsTest {
    /** Verifies immediate sending, dropped signals, and eligibility at the next interval boundary. */
    @Test
    fun throttleEmitsAtTheIntervalBoundary() =
        runTest {
            val edits = MutableSharedFlow<Unit>()
            val sentAt = mutableListOf<Long>()

            backgroundScope.launch {
                edits.throttleTyping(clock = testScheduler.timeSource).collect {
                    sentAt += testScheduler.currentTime
                }
            }
            runCurrent()

            edits.emit(Unit)
            runCurrent()
            assertEquals(listOf(0L), sentAt)

            advanceTimeBy(1_999)
            edits.emit(Unit)
            runCurrent()
            assertEquals(listOf(0L), sentAt)

            advanceTimeBy(1)
            runCurrent()
            assertEquals(listOf(0L), sentAt)

            edits.emit(Unit)
            runCurrent()
            assertEquals(listOf(0L, 2_000L), sentAt)
        }

    /** Verifies that a new signal restarts expiry and the label clears after the full timeout. */
    @Test
    fun typingExpiresAfterSilenceFromTheLatestSignal() =
        runTest {
            val signals = MutableSharedFlow<Unit>()
            val visible = mutableListOf<Boolean>()

            backgroundScope.launch {
                signals.typingVisibility().collect { visible += it }
            }
            runCurrent()
            assertEquals(listOf(false), visible)

            signals.emit(Unit)
            runCurrent()
            assertEquals(listOf(false, true), visible)

            advanceTimeBy(2_000)
            signals.emit(Unit)
            runCurrent()

            advanceTimeBy(2_999)
            runCurrent()
            assertEquals(listOf(false, true), visible)

            advanceTimeBy(1)
            runCurrent()
            assertEquals(listOf(false, true, false), visible)
        }
}
