package com.snakeaudio.adventure.audio

import com.snakeaudio.adventure.game.RelativePosition
import com.snakeaudio.adventure.settings.BeaconRate
import org.junit.Assert.*
import org.junit.Test

class AudioRulesTest {
    @Test fun beaconIsFasterWhenCloserAndRespectsRateSetting() {
        assertTrue(AudioRules.beaconIntervalMs(2) < AudioRules.beaconIntervalMs(10))
        assertEquals(700L, AudioRules.beaconIntervalMs(0))
        assertEquals(1200L, AudioRules.beaconIntervalMs(5))
        assertEquals(2400L, AudioRules.beaconIntervalMs(100))
        assertTrue(AudioRules.beaconIntervalMs(5, BeaconRate.FAST) < AudioRules.beaconIntervalMs(5, BeaconRate.NORMAL))
        assertTrue(AudioRules.beaconIntervalMs(5, BeaconRate.SLOW) > AudioRules.beaconIntervalMs(5, BeaconRate.NORMAL))
        assertTrue(AudioRules.beaconIntervalMs(0, BeaconRate.FAST) >= 350L)
    }

    @Test fun describesPositionsInPlainWords() {
        assertEquals("ahead and to your left", AudioRules.describeRelative(RelativePosition(3, -2)))
        assertEquals("behind and to your right", AudioRules.describeRelative(RelativePosition(-1, 4)))
        assertEquals("ahead", AudioRules.describeRelative(RelativePosition(5, 0)))
        assertEquals("right here", AudioRules.describeRelative(RelativePosition(0, 0)))
    }

    @Test fun describesFoodWithDistance() {
        assertEquals("ahead and to your left, 5 steps away", AudioRules.describeFood(RelativePosition(3, -2)))
        assertEquals("ahead, 1 step away", AudioRules.describeFood(RelativePosition(1, 0)))
    }

    @Test fun numbersAreSpokenAsWords() {
        assertEquals("two", AudioRules.word(2))
        assertEquals("twelve", AudioRules.word(12))
        assertEquals("20", AudioRules.word(20))
    }
}
