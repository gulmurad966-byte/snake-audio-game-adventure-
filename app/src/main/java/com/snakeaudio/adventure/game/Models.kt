package com.snakeaudio.adventure.game

/** Grid cell. x grows to the right, y grows downward (screen coordinates). */
data class Point(val x: Int, val y: Int) {
    operator fun plus(d: Direction) = Point(x + d.dx, y + d.dy)
}

enum class Direction(val dx: Int, val dy: Int) {
    UP(0, -1), DOWN(0, 1), LEFT(-1, 0), RIGHT(1, 0);

    val opposite: Direction
        get() = when (this) { UP -> DOWN; DOWN -> UP; LEFT -> RIGHT; RIGHT -> LEFT }

    /** Clockwise turn as seen on screen. */
    val turnRight: Direction
        get() = when (this) { UP -> RIGHT; RIGHT -> DOWN; DOWN -> LEFT; LEFT -> UP }

    val turnLeft: Direction get() = turnRight.opposite
}

/** A choice relative to the snake's current heading. The snake can never choose "backward". */
enum class Relative { FORWARD, LEFT, RIGHT }

/**
 * Position of a cell relative to the head, in the head's frame of reference.
 * ahead > 0 means in front of the snake, ahead < 0 behind it.
 * right > 0 means to the snake's right, right < 0 to its left.
 * The spatial audio layer maps this directly to pan (right) and front/back cues (ahead).
 */
data class RelativePosition(val ahead: Int, val right: Int)

fun relativePosition(head: Point, heading: Direction, target: Point): RelativePosition {
    val dx = target.x - head.x
    val dy = target.y - head.y
    val ahead = dx * heading.dx + dy * heading.dy
    val right = dx * (-heading.dy) + dy * heading.dx
    return RelativePosition(ahead, right)
}
