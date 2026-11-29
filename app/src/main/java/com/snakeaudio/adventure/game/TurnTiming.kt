package com.snakeaudio.adventure.game

/**
 * Decides whether a turn request should make the snake step immediately instead of waiting for the scheduled tick.
 * At 1 step per second a turn would otherwise wait up to a second. If at least [EARLY_FRACTION] of the step has already
 * elapsed, the step is taken now (the snake still moves exactly one cell and the timer restarts). Waiting is therefore at most
 * 40% of a step, and rapid turning can speed the snake up by at most 2.5 times.
 */
object TurnTiming {
    const val EARLY_FRACTION = 0.4f

    fun shouldStepNow(elapsedSinceLastStepMs: Long, intervalMs: Long): Boolean =
        elapsedSinceLastStepMs >= (intervalMs * EARLY_FRACTION).toLong()
}
