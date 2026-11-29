package com.snakeaudio.adventure.ui

/**
 * Decides which screen orientation to request. Gameplay is forced to landscape; every other screen
 * (menu, settings, tutorial, calibration, about) gets back whatever orientation was set before the game started.
 * Generic over the orientation value so it can be unit-tested without Android.
 */
class OrientationController<T>(private val landscape: T) {
    private var saved: T? = null
    private var inGameplay = false

    /** Returns the orientation to request now, or null when nothing should change. */
    fun onScreenChanged(isGameplay: Boolean, current: T): T? {
        if (isGameplay == inGameplay) return null
        inGameplay = isGameplay
        return if (isGameplay) {
            saved = current
            landscape
        } else {
            val restore = saved
            saved = null
            restore
        }
    }
}
