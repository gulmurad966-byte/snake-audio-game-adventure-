package com.snakeaudio.adventure.game

enum class Hazard { WALL, BODY }

/**
 * What happens if the snake commits to [direction] and keeps going straight.
 * "Steps" counts moves: 1 means the very next move is fatal.
 */
data class DirectionDanger(
    val relative: Relative,
    val direction: Direction,
    val wallSteps: Int,
    val bodySteps: Int?,
    val bodyCell: Point?
) {
    /** Moves until the first fatal move in this direction. */
    val fatalSteps: Int get() = bodySteps ?: wallSteps

    /** Whichever comes first. A body cell on the ray is always nearer than the wall behind it. */
    val hazard: Hazard get() = if (bodySteps != null) Hazard.BODY else Hazard.WALL
}

data class DangerReport(
    val forward: DirectionDanger,
    val left: DirectionDanger,
    val right: DirectionDanger
) {
    val all: List<DirectionDanger> get() = listOf(forward, left, right)
    fun of(relative: Relative): DirectionDanger = when (relative) {
        Relative.FORWARD -> forward
        Relative.LEFT -> left
        Relative.RIGHT -> right
    }
}

/**
 * Looks ahead along the three legal directions (forward, left, right; backward is never legal).
 *
 * Body prediction follows the real movement rules instead of treating every occupied cell as a wall:
 * before move d the tail has advanced d-1 times (minus one for each food eaten on the way), and the
 * segment at the tail on move d is vacated by that same move. So with the snake as head-first indices
 * 0..n-1, a segment at index i blocks move d only if i < n - d + g, where g = 1 if food lies on the
 * ray before that cell (the snake would have grown) and 0 otherwise.
 *
 * Assumes the snake goes straight in the chosen direction and that only the current food exists.
 */
object DangerPredictor {

    fun predict(game: SnakeGame): DangerReport =
        predict(game.config.width, game.config.height, game.snake, game.heading, game.food)

    fun predict(width: Int, height: Int, snake: List<Point>, heading: Direction, food: Point?): DangerReport {
        val indexOf = HashMap<Point, Int>(snake.size * 2)
        snake.forEachIndexed { i, p -> indexOf[p] = i }
        fun scan(rel: Relative, dir: Direction) = scanRay(rel, dir, width, height, snake, indexOf, food)
        return DangerReport(
            forward = scan(Relative.FORWARD, heading),
            left = scan(Relative.LEFT, heading.turnLeft),
            right = scan(Relative.RIGHT, heading.turnRight)
        )
    }

    private fun scanRay(
        rel: Relative, dir: Direction, width: Int, height: Int,
        snake: List<Point>, indexOf: Map<Point, Int>, food: Point?
    ): DirectionDanger {
        val head = snake.first()
        val n = snake.size
        val wallSteps = when (dir) {
            Direction.UP -> head.y + 1
            Direction.DOWN -> height - head.y
            Direction.LEFT -> head.x + 1
            Direction.RIGHT -> width - head.x
        }
        var cell = head + dir
        var d = 1
        var foodSeen = false
        while (d < wallSteps) { // cells strictly inside the grid
            val idx = indexOf[cell]
            if (idx != null) {
                val growth = if (foodSeen) 1 else 0
                if (idx < n - d + growth) return DirectionDanger(rel, dir, wallSteps, d, cell)
            }
            if (cell == food) foodSeen = true
            cell += dir
            d++
        }
        return DirectionDanger(rel, dir, wallSteps, null, null)
    }
}
