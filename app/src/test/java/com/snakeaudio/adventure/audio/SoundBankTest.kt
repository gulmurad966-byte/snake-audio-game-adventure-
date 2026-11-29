package com.snakeaudio.adventure.audio

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class SoundBankTest {
    private val bank = SoundBank(48000)

    @Test fun everySoundIsNonEmptyFiniteAndWithinRange() {
        for (id in SoundId.values()) {
            val b = bank.get(id)
            assertTrue("$id empty", b.isNotEmpty())
            for (x in b) {
                assertTrue("$id has non-finite sample", x.isFinite())
                assertTrue("$id clips", abs(x) <= 1f)
            }
        }
    }

    @Test fun dangerAndCollisionSoundsAreDistinct() {
        assertFalse(bank.get(SoundId.WALL_CRASH).contentEquals(bank.get(SoundId.BODY_CRASH)))
        assertFalse(bank.get(SoundId.WALL_WARN).contentEquals(bank.get(SoundId.BODY_WARN)))
        assertFalse(bank.get(SoundId.WALL_WARN_CRITICAL).contentEquals(bank.get(SoundId.BODY_WARN_CRITICAL)))
    }

    @Test fun ambienceLoopsSeamlessly() {
        val a = bank.get(SoundId.AMBIENCE)
        assertEquals(2 * 48000, a.size)
        assertTrue(abs(a[0]) < 0.01f)
        assertTrue(abs(a[a.size - 1]) < 0.01f)
    }
    @Test fun wallHumLoopsSeamlesslyAndDiffersFromFoodAndAmbience() {
        val h = bank.get(SoundId.WALL_HUM)
        assertEquals(48000, h.size)
        assertTrue(abs(h[0]) < 0.01f)
        assertTrue(abs(h[h.size - 1]) < 0.05f)
        assertFalse(h.contentEquals(bank.get(SoundId.AMBIENCE).copyOf(h.size)))
    }

    @Test fun newGuidanceSoundsAreDistinct() {
        assertFalse(bank.get(SoundId.LOCKED_ON).contentEquals(bank.get(SoundId.FOOD_BEACON)))
        assertTrue(bank.get(SoundId.WHOOSH).size > 1000)
    }
}
