package com.snakeaudio.adventure.ui

import com.snakeaudio.adventure.game.DeathCause
import com.snakeaudio.adventure.game.Direction
import com.snakeaudio.adventure.game.GameMode
import com.snakeaudio.adventure.game.GameStatus
import com.snakeaudio.adventure.game.Point

data class UiState(
    val width: Int = 20,
    val height: Int = 15,
    val snake: List<Point> = emptyList(),
    val food: Point? = null,
    val heading: Direction = Direction.RIGHT,
    val score: Int = 0,
    val level: Int = 1,
    val highScore: Int = 0,
    /** READY = instructions and countdown are running; the snake is not moving yet. */
    val status: GameStatus = GameStatus.READY,
    val countdown: Int? = null,
    val deathCause: DeathCause? = null,
    val mode: GameMode = GameMode.CLASSIC,
    val newHighScore: Boolean = false,
    val active: Boolean = false
)

/** Sounds that the calibration screen can play from the front, right, back or left. */
enum class DemoSound(val label: String) {
    FOOD_CHIME("Food chime"),
    LOCKED_ON("Locked on chime"),
    WALL_HUM("Wall hum"),
    SNAKE_SLITHER("Snake slither"),
    TURN_WHOOSH("Turn whoosh"),
    WALL_WARNING("Wall warning"),
    BODY_WARNING("Body warning")
}

val DEMO_DIRECTIONS = listOf("front", "right", "back", "left")

enum class TestSound {
    DIRECT_LEFT, DIRECT_RIGHT, FRONT_CENTER, REAR_CENTER,
    FRONT_LEFT, FRONT_RIGHT, REAR_LEFT, REAR_RIGHT,
    FOOD, WALL_WARNING, BODY_WARNING, WALL_COLLISION, BODY_COLLISION, GAME_OVER
}
