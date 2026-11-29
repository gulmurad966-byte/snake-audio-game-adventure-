package com.snakeaudio.adventure.settings

import org.junit.Assert.*
import org.junit.Test

class SettingsTest {
    @Test fun atLeastOneControlMethodStaysOn() {
        val s = Settings(swipeControls = true, directionButtons = false)
        assertTrue(s.withSwipe(false).directionButtons)
        val t = Settings(swipeControls = false, directionButtons = true)
        assertTrue(t.withButtons(false).swipeControls)
    }

    @Test fun turningOneOffKeepsOtherUnchangedWhenBothOn() {
        val s = Settings()
        val a = s.withSwipe(false)
        assertFalse(a.swipeControls); assertTrue(a.directionButtons)
    }

    @Test fun defaultsAreSane() {
        val d = Settings()
        assertTrue(d.spatialAudio)
        assertTrue(d.foodGuidance)
        assertTrue(d.swipeControls || d.directionButtons)
        assertTrue(d.foodVolume in 0f..1f && d.wallVolume in 0f..1f && d.bodyVolume in 0f..1f)
    }
}
