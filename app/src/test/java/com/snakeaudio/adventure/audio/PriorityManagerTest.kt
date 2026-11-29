package com.snakeaudio.adventure.audio

import org.junit.Assert.*
import org.junit.Test

class PriorityManagerTest {
    @Test fun orderMatchesTheSpecification() {
        val order = listOf(
            SoundCategory.COLLISION, SoundCategory.IMMEDIATE_DANGER, SoundCategory.SAFE_DIRECTION,
            SoundCategory.DANGER_WARNING, SoundCategory.FOOD_LOCATION, SoundCategory.FOOD_COLLECT,
            SoundCategory.MOVEMENT, SoundCategory.AMBIENCE
        )
        assertEquals(order.map { it.priority }, order.map { it.priority }.sorted())
        assertEquals(order.size, order.map { it.priority }.distinct().size)
    }

    @Test fun lowerPrioritiesAreSuppressedDuringImmediateDanger() {
        val pm = PriorityManager()
        pm.notifyPlayed(SoundCategory.IMMEDIATE_DANGER, 1000)
        assertFalse(pm.allows(SoundCategory.FOOD_LOCATION, 1100))
        assertFalse(pm.allows(SoundCategory.MOVEMENT, 1100))
        assertTrue(pm.allows(SoundCategory.IMMEDIATE_DANGER, 1100))
        assertTrue(pm.allows(SoundCategory.COLLISION, 1100))
        assertTrue(pm.allows(SoundCategory.FOOD_LOCATION, 1400))
    }

    @Test fun warningsDuckFoodMovementAndAmbienceButDoNotBlockThem() {
        val pm = PriorityManager()
        pm.notifyPlayed(SoundCategory.DANGER_WARNING, 0)
        assertTrue(pm.allows(SoundCategory.FOOD_LOCATION, 100))
        assertEquals(0.3f, pm.gainFor(SoundCategory.FOOD_LOCATION, 100), 1e-6f)
        assertEquals(0.1f, pm.gainFor(SoundCategory.AMBIENCE, 100), 1e-6f)
        assertEquals(1f, pm.gainFor(SoundCategory.FOOD_LOCATION, 1000), 1e-6f)
    }

    @Test fun safeDirectionCuesDuckLowerSoundsLonger() {
        val pm = PriorityManager()
        pm.notifyPlayed(SoundCategory.SAFE_DIRECTION, 0)
        assertEquals(0.3f, pm.gainFor(SoundCategory.MOVEMENT, 500), 1e-6f)
        assertEquals(1f, pm.gainFor(SoundCategory.MOVEMENT, 700), 1e-6f)
    }

    @Test fun importantSoundsAreNeverDucked() {
        val pm = PriorityManager()
        pm.notifyPlayed(SoundCategory.COLLISION, 0)
        for (c in listOf(SoundCategory.COLLISION, SoundCategory.IMMEDIATE_DANGER, SoundCategory.SAFE_DIRECTION, SoundCategory.DANGER_WARNING)) {
            assertEquals("$c", 1f, pm.gainFor(c, 10), 0f)
        }
    }

    @Test fun collisionHoldCoversGameOverJingle() {
        val pm = PriorityManager()
        pm.notifyPlayed(SoundCategory.COLLISION, 0)
        assertFalse(pm.allows(SoundCategory.FOOD_COLLECT, 2000))
        assertTrue(pm.allows(SoundCategory.FOOD_COLLECT, 2600))
    }

    @Test fun resetClearsEverything() {
        val pm = PriorityManager()
        pm.notifyPlayed(SoundCategory.COLLISION, 0)
        pm.reset()
        assertTrue(pm.allows(SoundCategory.MOVEMENT, 10))
        assertEquals(1f, pm.gainFor(SoundCategory.MOVEMENT, 10), 0f)
    }
}
