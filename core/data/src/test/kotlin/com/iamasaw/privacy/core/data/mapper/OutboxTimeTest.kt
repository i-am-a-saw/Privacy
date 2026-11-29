package com.iamasaw.privacy.core.data.mapper

import org.junit.Assert.assertEquals
import org.junit.Test

class OutboxTimeTest {
    @Test
    fun backwardClockCannotMoveANewMessageBeforeThePreviousOne() {
        assertEquals(
            201L,
            nextOutgoingMicros(now = 100L, previous = 200L),
        )
    }

    @Test
    fun sameClockTickStillProducesStrictOrdering() {
        assertEquals(
            201L,
            nextOutgoingMicros(now = 200L, previous = 200L),
        )
        assertEquals(
            300L,
            nextOutgoingMicros(now = 300L, previous = 200L),
        )
    }
}
