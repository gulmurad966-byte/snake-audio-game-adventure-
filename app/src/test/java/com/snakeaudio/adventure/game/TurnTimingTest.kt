package com.snakeaudio.adventure.game

import org.junit.Assert.*
import org.junit.Test

class TurnTimingTest {
    @Test fun stepsNowOnceFortyPercentOfTheStepHasPassed() {
        assertFalse(TurnTiming.shouldStepNow(439, 1100))
        assertTrue(TurnTiming.shouldStepNow(440, 1100))
        assertTrue(TurnTiming.shouldStepNow(1100, 1100))
    }

    @Test fun waitIsNeverMoreThanFortyPercentOfTheStep() {
        for (interval in listOf(1600L, 1100L, 750L, 405L, 150L)) {
            val wait = (interval * TurnTiming.EARLY_FRACTION).toLong()
            assertTrue(wait <= interval * 0.4 + 1)
            assertTrue(TurnTiming.shouldStepNow(wait, interval))
        }
    }

    @Test fun rapidTurningCannotMoreThanRoughlyDoubleTheSpeed() {
        // Worst case: a turn every time the early threshold is reached = one step per 0.4 interval = 2.5x.
        assertTrue(1.0f / TurnTiming.EARLY_FRACTION <= 2.5f + 1e-6f)
    }
}
