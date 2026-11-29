package com.snakeaudio.adventure.game

import kotlin.math.pow

/** Multiplies the step interval: Easy is slower, Advanced is faster. */
enum class Difficulty(val factor: Double) {
    EASY(1.3),
    NORMAL(1.0),
    ADVANCED(0.8)
}

/** Player-chosen speed adjustment on top of difficulty. */
enum class GameSpeed(val factor: Double) {
    VERY_SLOW(1.5),
    SLOW(1.25),
    NORMAL(1.0),
    FAST(0.8)
}

/**
 * @param foodPerLevel food needed per level
 * @param speedFactor extra speed multiplier for the mode
 * @param floorMs the fastest the game may ever tick in this mode (the game never becomes uncontrollably fast)
 * @param forgiving Practice mode: hitting a wall or the body does not end the game, the snake just stops
 */
enum class GameMode(val foodPerLevel: Int, val speedFactor: Double, val floorMs: Long, val forgiving: Boolean) {
    CLASSIC(3, 1.0, 220L, false),
    AUDIO_3D(3, 1.0, 220L, false),
    PRACTICE(1_000_000, 1.0, 220L, true),
    CHALLENGE(2, 0.85, 150L, false)
}

data class GameConfig(
    val width: Int = 20,
    val height: Int = 15,
    val difficulty: Difficulty = Difficulty.NORMAL,
    val mode: GameMode = GameMode.CLASSIC,
    val speed: GameSpeed = GameSpeed.NORMAL,
    val initialLength: Int = 3,
    val pointsPerFood: Int = 10
) {
    init {
        require(width >= 6 && height >= 6) { "Grid must be at least 6x6" }
        require(initialLength in 2..(width / 2 + 1)) { "Invalid initial length" }
        require(pointsPerFood > 0) { "pointsPerFood must be positive" }
    }
}

/**
 * Milliseconds per grid step.
 *
 * Why this exists: the first version started at 320 ms per step on a 20 x 15 board, so the snake reached a wall
 * about 3 seconds after the game began, which is not enough time for a blind player to learn the controls.
 * Normal difficulty now starts at 1100 ms per step (about 11 seconds from the centre to a wall) and speeds up
 * gradually (about 10% per level). Practice mode is a constant, very slow pace.
 */
object SpeedCurve {
    private val TABLE = longArrayOf(1100, 950, 850, 750, 670, 600, 540, 490, 445, 405)
    const val PRACTICE_BASE_MS = 1600L

    fun intervalMs(config: GameConfig, level: Int): Long {
        val lvl = level.coerceAtLeast(1)
        val base = when {
            config.mode == GameMode.PRACTICE -> PRACTICE_BASE_MS.toDouble()
            lvl <= TABLE.size -> TABLE[lvl - 1].toDouble()
            else -> TABLE.last() * 0.93.pow(lvl - TABLE.size)
        }
        val t = base * config.difficulty.factor * config.mode.speedFactor * config.speed.factor
        return t.toLong().coerceAtLeast(config.mode.floorMs)
    }
}
