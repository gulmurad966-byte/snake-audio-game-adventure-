package com.snakeaudio.adventure.ui

import org.junit.Assert.*
import org.junit.Test

class OrientationControllerTest {
    private val landscape = 6
    private val unspecified = -1

    @Test fun enteringGameplayForcesLandscapeAndLeavingRestoresTheDefault() {
        val c = OrientationController(landscape)
        assertNull("main menu at start: nothing to change", c.onScreenChanged(false, unspecified))
        assertEquals(landscape, c.onScreenChanged(true, unspecified))
        assertNull("staying in gameplay changes nothing", c.onScreenChanged(true, landscape))
        assertEquals(unspecified, c.onScreenChanged(false, landscape))
    }

    @Test fun settingsOpenedFromPauseRestoresAndReturningToTheGameIsLandscapeAgain() {
        val c = OrientationController(landscape)
        assertEquals(landscape, c.onScreenChanged(true, unspecified))
        assertEquals("settings", unspecified, c.onScreenChanged(false, landscape))
        assertEquals("back to the game", landscape, c.onScreenChanged(true, unspecified))
        assertEquals("main menu", unspecified, c.onScreenChanged(false, landscape))
    }

    @Test fun aPreviousExplicitOrientationIsRestoredNotJustTheDefault() {
        val portraitLock = 1
        val c = OrientationController(landscape)
        assertEquals(landscape, c.onScreenChanged(true, portraitLock))
        assertEquals(portraitLock, c.onScreenChanged(false, landscape))
    }

    @Test fun leavingWithoutEverEnteringDoesNothing() {
        val c = OrientationController(landscape)
        assertNull(c.onScreenChanged(false, unspecified))
        assertNull(c.onScreenChanged(false, unspecified))
    }
}
