package com.snakeaudio.adventure.audio

import com.snakeaudio.adventure.game.RelativePosition
import kotlin.math.max

data class GuidanceParams(val gain: Float, val rate: Float)

/**
 * Food Guidance Audio. The food chime always plays from the food's true position (head-relative, so it
 * rotates with the snake). On top of that, closer food is louder and HIGHER in pitch, farther food is quieter
 * and LOWER; moving toward the food adds a small extra lift, moving away a small drop, so the player hears
 * the trend after every single step. Practice mode adds extra volume.
 */
object FoodGuidance {
    fun params(distance: Int, maxDistance: Int, trend: Int, practice: Boolean): GuidanceParams {
        val proximity = (1f - distance.toFloat() / max(maxDistance, 1)).coerceIn(0f, 1f)
        var gain = 0.35f + 0.65f * proximity
        var rate = 0.85f + 0.45f * proximity
        if (trend < 0) { gain += 0.1f; rate += 0.05f }
        if (trend > 0) { gain -= 0.1f; rate -= 0.05f }
        if (practice) gain *= 1.25f
        return GuidanceParams(gain.coerceIn(0.15f, 1.4f), rate.coerceIn(0.75f, 1.45f))
    }

    /** Food exactly in line with the snake's current direction: straight ahead on the same row or column. */
    fun isLockedOn(rel: RelativePosition): Boolean = rel.right == 0 && rel.ahead > 0
}

/** Low steady wall hum: only within [MAX_STEPS] steps; louder as the wall gets closer; side walls are quieter. */
object WallHum {
    const val MAX_STEPS = 3

    fun gain(steps: Int, forward: Boolean): Float {
        if (steps < 1 || steps > MAX_STEPS) return 0f
        val base = when (steps) { 1 -> 1f; 2 -> 0.7f; else -> 0.4f }
        return if (forward) base else base * 0.6f
    }
}
