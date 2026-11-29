package com.snakeaudio.adventure.game

import org.junit.Assert.*
import org.junit.Test

class DangerPredictorTest {

    private fun predict(snake: List<Point>, heading: Direction, food: Point? = null, w: Int = 20, h: Int = 15) =
        DangerPredictor.predict(w, h, snake, heading, food)

    private fun horizontal(x: Int, y: Int, len: Int = 3) = List(len) { Point(x - it, y) }

    @Test fun wallDistanceForwardLeftRight() {
        val r = predict(horizontal(5, 5), Direction.RIGHT)
        assertEquals(15, r.forward.wallSteps)   // cells x=6..19 free, 15th move is fatal
        assertEquals(6, r.left.wallSteps)       // left of RIGHT is UP: y=5 -> 6 moves
        assertEquals(10, r.right.wallSteps)     // right of RIGHT is DOWN: 15-5
        assertEquals(Direction.UP, r.left.direction)
        assertEquals(Direction.DOWN, r.right.direction)
    }

    @Test fun immediateWallIsOneStep() {
        val r = predict(horizontal(19, 5), Direction.RIGHT)
        assertEquals(1, r.forward.wallSteps)
        assertEquals(Hazard.WALL, r.forward.hazard)
        assertEquals(1, r.forward.fatalSteps)
    }

    @Test fun noBodyHazardWhenPathIsClear() {
        val r = predict(horizontal(5, 5), Direction.RIGHT)
        r.all.forEach { assertNull(it.bodySteps); assertEquals(Hazard.WALL, it.hazard) }
    }

    @Test fun adjacentBodySegmentIsImmediateBodyDanger() {
        val snake = listOf(Point(3, 3), Point(3, 4), Point(4, 4), Point(4, 3), Point(4, 2))
        val r = predict(snake, Direction.UP)
        assertEquals(1, r.right.bodySteps)
        assertEquals(Point(4, 3), r.right.bodyCell)
        assertEquals(Hazard.BODY, r.right.hazard)
    }

    @Test fun tailCellIsNotADangerWhenSnakeIsNotGrowing() {
        val snake = listOf(Point(2, 2), Point(2, 3), Point(3, 3), Point(3, 2))
        val r = predict(snake, Direction.UP)
        assertNull("tail vacates this tick", r.right.bodySteps)
    }

    @Test fun tailCellBecomesDangerIfFoodIsOnTheSameMove() {
        // Food directly ahead on the ray would be eaten first, so later tail cells stay occupied.
        val snake = listOf(Point(5, 5), Point(4, 5), Point(4, 6), Point(4, 7), Point(5, 7), Point(6, 7))
        val noFood = predict(snake, Direction.RIGHT)
        assertNull("tail-adjacent cell vacated by move 2", noFood.right.bodySteps)
        val withFood = predict(snake, Direction.RIGHT, food = Point(5, 6))
        assertEquals(2, withFood.right.bodySteps)
        assertEquals(Point(5, 7), withFood.right.bodyCell)
    }

    @Test fun longerSnakeStillBlocksTheSameCell() {
        val snake = listOf(Point(5, 5), Point(4, 5), Point(4, 6), Point(4, 7), Point(5, 7), Point(6, 7), Point(7, 7))
        val r = predict(snake, Direction.RIGHT)
        assertEquals(2, r.right.bodySteps)
    }

    @Test fun reportUpdatesAsTheSnakeMoves() {
        val g = SnakeGame(GameConfig(width = 12, height = 10))
        g.restore(listOf(Point(8, 5), Point(7, 5), Point(6, 5)), Direction.RIGHT, Point(0, 0))
        val before = DangerPredictor.predict(g).forward.wallSteps
        g.step()
        assertEquals(before - 1, DangerPredictor.predict(g).forward.wallSteps)
    }

    @Test fun relativePositionMapsAheadAndRight() {
        val head = Point(5, 5)
        assertEquals(RelativePosition(3, 0), relativePosition(head, Direction.RIGHT, Point(8, 5)))
        assertEquals(RelativePosition(0, 2), relativePosition(head, Direction.RIGHT, Point(5, 7)))   // below = right of RIGHT
        assertEquals(RelativePosition(0, -2), relativePosition(head, Direction.RIGHT, Point(5, 3)))
        assertEquals(RelativePosition(2, 0), relativePosition(head, Direction.UP, Point(5, 3)))
        assertEquals(RelativePosition(0, 3), relativePosition(head, Direction.UP, Point(8, 5)))
        assertEquals(RelativePosition(-2, 0), relativePosition(head, Direction.DOWN, Point(5, 3)))
        assertEquals(RelativePosition(0, 3), relativePosition(head, Direction.DOWN, Point(2, 5)))
    }
}
