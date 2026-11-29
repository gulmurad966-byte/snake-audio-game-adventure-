package com.snakeaudio.adventure.game

import kotlin.random.Random

enum class GameStatus { READY, RUNNING, PAUSED, GAME_OVER, WON }
enum class DeathCause { WALL, BODY }

sealed interface StepResult {
    /** Game is not running; nothing happened. */
    object Ignored : StepResult
    data class Moved(val head: Point) : StepResult
    data class AteFood(val head: Point, val score: Int, val levelUp: Boolean, val level: Int) : StepResult
    data class Died(val cause: DeathCause, val finalScore: Int) : StepResult
    /** Practice mode only: the snake hit something and stayed where it was. The game continues. */
    data class Bumped(val cause: DeathCause) : StepResult
    /** The snake filled the entire grid. */
    data class Won(val finalScore: Int) : StepResult
}

/**
 * Pure game logic: no Android, no rendering, no audio, no clock.
 * The caller decides when to call [step] (one call = one tick).
 */
class SnakeGame(val config: GameConfig, private val random: Random = Random.Default) {

    /** Head first. */
    private val body = ArrayDeque<Point>()
    /** The player's latest valid request. Only ONE is ever kept; a newer valid request replaces it. */
    private var requested: Direction? = null

    var heading: Direction = Direction.RIGHT
        private set
    var food: Point? = null
        private set
    var score: Int = 0
        private set
    var foodEaten: Int = 0
        private set
    var status: GameStatus = GameStatus.READY
        private set
    var deathCause: DeathCause? = null
        private set

    val snake: List<Point> get() = body.toList()
    val head: Point get() = body.first()
    val length: Int get() = body.size
    val level: Int get() = levelFor(foodEaten)
    val tickIntervalMs: Long get() = SpeedCurve.intervalMs(config, level)

    init { reset() }

    private fun levelFor(eaten: Int) = 1 + eaten / config.mode.foodPerLevel

    fun reset() {
        body.clear()
        requested = null
        val y = config.height / 2
        val headX = config.width / 2
        for (i in 0 until config.initialLength) body.addLast(Point(headX - i, y))
        heading = Direction.RIGHT
        score = 0
        foodEaten = 0
        deathCause = null
        status = GameStatus.READY
        food = spawnFood()
    }

    fun start() { if (status == GameStatus.READY) status = GameStatus.RUNNING }
    fun pause() { if (status == GameStatus.RUNNING) status = GameStatus.PAUSED }
    fun resume() { if (status == GameStatus.PAUSED) status = GameStatus.RUNNING }
    fun restart() { reset(); status = GameStatus.RUNNING }

    /** The turn that will be applied on the next step, or null when the snake simply continues. */
    val pendingDirection: Direction? get() = requested

    /**
     * Absolute-direction steering: [d] is the screen direction the player wants (up, down, left or right).
     *
     * There is no queue. Only the latest valid request is kept, so an old request can never override a newer one.
     * Validity is checked against [heading], the direction the snake last actually moved:
     *  - a perpendicular direction is accepted and applied on the very next step (never needs an intermediate turn);
     *  - the exact opposite of [heading] is an illegal 180-degree reversal: rejected, and any earlier valid request stays;
     *  - the same direction as [heading] means "keep going straight": it cancels a pending turn.
     * Returns true only when this call set a new pending turn.
     */
    fun queueDirection(d: Direction): Boolean {
        if (status != GameStatus.RUNNING) return false
        if (d == heading) { requested = null; return false }
        if (d == heading.opposite) return false
        if (requested == d) return false
        requested = d
        return true
    }

    fun step(): StepResult {
        if (status != GameStatus.RUNNING) return StepResult.Ignored
        requested?.let { heading = it; requested = null }

        val next = body.first() + heading
        if (next.x !in 0 until config.width || next.y !in 0 until config.height) return fatal(DeathCause.WALL)

        val eats = next == food
        // The tail cell is vacated this tick unless the snake is growing, so stepping into it is legal.
        val tail = body.last()
        if (next in body && !(next == tail && !eats)) return fatal(DeathCause.BODY)

        body.addFirst(next)
        if (!eats) {
            body.removeLast()
            return StepResult.Moved(next)
        }

        val before = level
        score += config.pointsPerFood
        foodEaten++
        food = spawnFood()
        if (food == null) {
            status = GameStatus.WON
            return StepResult.Won(score)
        }
        return StepResult.AteFood(next, score, level > before, level)
    }

    private fun fatal(cause: DeathCause): StepResult =
        if (config.mode.forgiving) StepResult.Bumped(cause) else die(cause)

    private fun die(cause: DeathCause): StepResult {
        status = GameStatus.GAME_OVER
        deathCause = cause
        return StepResult.Died(cause, score)
    }

    /** Uniformly random free cell, or null when the grid is completely full. */
    private fun spawnFood(): Point? {
        val occupied = body.toHashSet()
        val free = config.width * config.height - occupied.size
        if (free <= 0) return null
        var pick = random.nextInt(free)
        for (y in 0 until config.height) for (x in 0 until config.width) {
            val p = Point(x, y)
            if (p !in occupied) {
                if (pick == 0) return p
                pick--
            }
        }
        return null
    }

    /** Load an exact state (used by tests and by resume-after-process-death). Head first. */
    fun restore(
        snake: List<Point>,
        heading: Direction,
        food: Point?,
        score: Int = 0,
        foodEaten: Int = 0,
        status: GameStatus = GameStatus.RUNNING
    ) {
        require(snake.size >= 2) { "Snake needs at least 2 cells" }
        require(snake.toSet().size == snake.size) { "Snake overlaps itself" }
        require(snake.all { it.x in 0 until config.width && it.y in 0 until config.height }) { "Snake out of bounds" }
        require(snake.zipWithNext().all { (a, b) -> kotlin.math.abs(a.x - b.x) + kotlin.math.abs(a.y - b.y) == 1 }) {
            "Snake cells must be contiguous"
        }
        require(food == null || (food !in snake && food.x in 0 until config.width && food.y in 0 until config.height)) {
            "Invalid food position"
        }
        body.clear()
        body.addAll(snake)
        requested = null
        this.heading = heading
        this.food = food
        this.score = score
        this.foodEaten = foodEaten
        this.status = status
        this.deathCause = null
    }
}
