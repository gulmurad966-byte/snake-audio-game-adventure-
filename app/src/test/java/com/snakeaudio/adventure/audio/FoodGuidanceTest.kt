package com.snakeaudio.adventure.audio

import com.snakeaudio.adventure.game.RelativePosition
import org.junit.Assert.*
import org.junit.Test

class FoodGuidanceTest {
    private val max = 35

    @Test fun closerFoodIsLouderAndHigher() {
        val near = FoodGuidance.params(2, max, 0, false)
        val far = FoodGuidance.params(30, max, 0, false)
        assertTrue(near.gain > far.gain)
        assertTrue(near.rate > far.rate)
    }

    @Test fun endpointsOfTheRange() {
        val atFood = FoodGuidance.params(0, max, 0, false)
        assertEquals(1.0f, atFood.gain, 1e-4f)
        assertEquals(1.3f, atFood.rate, 1e-4f)
        val farthest = FoodGuidance.params(max, max, 0, false)
        assertEquals(0.35f, farthest.gain, 1e-4f)
        assertEquals(0.85f, farthest.rate, 1e-4f)
    }

    @Test fun movingTowardLiftsAndMovingAwayDropsTheSound() {
        val toward = FoodGuidance.params(17, max, -1, false)
        val same = FoodGuidance.params(17, max, 0, false)
        val away = FoodGuidance.params(17, max, +1, false)
        assertTrue(toward.gain > same.gain && same.gain > away.gain)
        assertTrue(toward.rate > same.rate && same.rate > away.rate)
    }

    @Test fun practiceModeIsLouder() {
        assertTrue(FoodGuidance.params(17, max, 0, true).gain > FoodGuidance.params(17, max, 0, false).gain)
    }

    @Test fun valuesStayInSafeRanges() {
        for (d in 0..70) for (t in -1..1) for (p in listOf(false, true)) {
            val g = FoodGuidance.params(d, max, t, p)
            assertTrue(g.gain in 0.15f..1.4f)
            assertTrue(g.rate in 0.75f..1.45f)
        }
    }

    @Test fun lockedOnOnlyWhenFoodIsStraightAhead() {
        assertTrue(FoodGuidance.isLockedOn(RelativePosition(3, 0)))
        assertFalse(FoodGuidance.isLockedOn(RelativePosition(3, 1)))
        assertFalse(FoodGuidance.isLockedOn(RelativePosition(0, 0)))
        assertFalse(FoodGuidance.isLockedOn(RelativePosition(-3, 0)))
        assertFalse(FoodGuidance.isLockedOn(RelativePosition(0, 4)))
    }

    @Test fun wallHumOnlyWithinThreeStepsAndGrowsLouder() {
        assertEquals(0f, WallHum.gain(4, true), 0f)
        assertEquals(0f, WallHum.gain(0, true), 0f)
        assertEquals(0.4f, WallHum.gain(3, true), 1e-6f)
        assertEquals(0.7f, WallHum.gain(2, true), 1e-6f)
        assertEquals(1f, WallHum.gain(1, true), 1e-6f)
        assertTrue(WallHum.gain(1, true) > WallHum.gain(2, true) && WallHum.gain(2, true) > WallHum.gain(3, true))
    }

    @Test fun sideWallsAreQuieterThanTheWallAhead() {
        for (s in 1..3) assertTrue(WallHum.gain(s, false) < WallHum.gain(s, true))
    }
}
