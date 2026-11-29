package com.snakeaudio.adventure.controls

import com.snakeaudio.adventure.game.Direction
import kotlin.math.abs
import kotlin.math.max

/** Turns finger movement into one of the four ABSOLUTE screen directions (finger up = snake up). */
object SwipeMath {
    /**
     * @param dx finger movement to the right (positive) or left (negative), in pixels
     * @param dy finger movement down (positive) or up (negative), in pixels
     * @param minDistance the finger must have travelled at least this far
     * @param diagonalToDominant true: a diagonal movement counts as its larger axis (gameplay).
     *        false: the movement must be clearly horizontal or vertical (menus).
     * @return the direction, or null if the movement is too small (or too diagonal when not allowed)
     */
    fun classify(dx: Float, dy: Float, minDistance: Float, diagonalToDominant: Boolean): Direction? {
        val ax = abs(dx)
        val ay = abs(dy)
        if (max(ax, ay) < minDistance) return null
        if (!diagonalToDominant && !(ax >= ay * 1.4f || ay >= ax * 1.4f)) return null
        return if (ax >= ay) (if (dx > 0f) Direction.RIGHT else Direction.LEFT)
        else (if (dy > 0f) Direction.DOWN else Direction.UP)
    }
}
