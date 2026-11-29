package com.snakeaudio.adventure.game

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/** Absolute-direction steering: finger up = snake up, applied on the very next step, one pending request at most. */
class DirectionControlTest {
    private val config = GameConfig(width = 20, height = 15)

    /** Three-cell snake with its head at (10, 7), moving in [heading], food far away. */
    private fun gameMoving(heading: Direction): SnakeGame {
        val head = Point(10, 7)
        val snake = listOf(head, Point(head.x - heading.dx, head.y - heading.dy), Point(head.x - 2 * heading.dx, head.y - 2 * heading.dy))
        val g = SnakeGame(config, Random(1))
        g.restore(snake, heading, Point(0, 0))
        return g
    }

    private fun turn(from: Direction, to: Direction) {
        val g = gameMoving(from)
        assertTrue("$from -> $to must be accepted", g.queueDirection(to))
        val before = g.head
        val r = g.step()
        assertEquals("first step after the swipe already goes $to", StepResult.Moved(Point(before.x + to.dx, before.y + to.dy)), r)
        assertEquals(to, g.heading)
    }

    @Test fun upToLeft() = turn(Direction.UP, Direction.LEFT)
    @Test fun upToRight() = turn(Direction.UP, Direction.RIGHT)
    @Test fun downToLeft() = turn(Direction.DOWN, Direction.LEFT)
    @Test fun downToRight() = turn(Direction.DOWN, Direction.RIGHT)
    @Test fun leftToUp() = turn(Direction.LEFT, Direction.UP)
    @Test fun leftToDown() = turn(Direction.LEFT, Direction.DOWN)
    @Test fun rightToUp() = turn(Direction.RIGHT, Direction.UP)
    @Test fun rightToDown() = turn(Direction.RIGHT, Direction.DOWN)

    @Test fun everyPerpendicularTurnIsAcceptedFromEveryHeading() {
        for (from in Direction.values()) for (to in Direction.values()) {
            if (to == from || to == from.opposite) continue
            turn(from, to)
        }
    }

    @Test fun illegalReversalIsRejectedAndTheSnakeKeepsGoing() {
        for (h in Direction.values()) {
            val g = gameMoving(h)
            assertFalse("$h -> ${h.opposite}", g.queueDirection(h.opposite))
            assertNull(g.pendingDirection)
            val before = g.head
            assertEquals(StepResult.Moved(Point(before.x + h.dx, before.y + h.dy)), g.step())
            assertEquals(GameStatus.RUNNING, g.status)
        }
    }

    @Test fun nothingChangesUntilTheStep() {
        val g = gameMoving(Direction.UP)
        g.queueDirection(Direction.LEFT)
        assertEquals(Direction.UP, g.heading)
        assertEquals(Direction.LEFT, g.pendingDirection)
        g.step()
        assertEquals(Direction.LEFT, g.heading)
        assertNull("request is consumed by the step", g.pendingDirection)
    }

    @Test fun oneSwipeIsExactlyOneCommand() {
        val g = gameMoving(Direction.UP)
        assertTrue(g.queueDirection(Direction.LEFT))
        assertFalse("duplicate of the pending request", g.queueDirection(Direction.LEFT))
        assertEquals(Direction.LEFT, g.pendingDirection)
        assertTrue(g.step() is StepResult.Moved)
        assertFalse("already heading LEFT", g.queueDirection(Direction.LEFT))
    }

    @Test fun multipleQuickSwipesLatestValidWins() {
        val g = gameMoving(Direction.UP)
        assertTrue(g.queueDirection(Direction.LEFT))
        assertTrue(g.queueDirection(Direction.RIGHT)) // changed mind before the step
        assertEquals(Direction.RIGHT, g.pendingDirection)
        val before = g.head
        assertEquals(StepResult.Moved(Point(before.x + 1, before.y)), g.step())
    }

    @Test fun noStaleCommandOverridesAnewerSwipe() {
        val g = gameMoving(Direction.UP)
        g.queueDirection(Direction.LEFT)
        assertFalse(g.queueDirection(Direction.UP))
        assertNull("going straight again cancels the old LEFT request", g.pendingDirection)
        val before = g.head
        assertEquals(StepResult.Moved(Point(before.x, before.y - 1)), g.step())
    }

    @Test fun rejectedReversalDoesNotEraseAValidPendingTurn() {
        val g = gameMoving(Direction.UP)
        g.queueDirection(Direction.LEFT)
        assertFalse(g.queueDirection(Direction.DOWN)) // reverse of UP
        assertEquals(Direction.LEFT, g.pendingDirection)
        val before = g.head
        assertEquals(StepResult.Moved(Point(before.x - 1, before.y)), g.step())
    }

    @Test fun aQuickUTurnNeedsTwoSteps_neverAnInstantReversal() {
        val g = gameMoving(Direction.RIGHT)
        g.queueDirection(Direction.UP)
        g.step()
        assertTrue(g.queueDirection(Direction.LEFT)) // valid now: heading is UP
        val r = g.step()
        assertTrue(r is StepResult.Moved)
        assertEquals(Direction.LEFT, g.heading)
    }

    @Test fun requestsAreIgnoredWhenNotRunning() {
        val g = gameMoving(Direction.UP)
        g.pause()
        assertFalse(g.queueDirection(Direction.LEFT))
        assertNull(g.pendingDirection)
    }

    @Test fun restartClearsAnyPendingRequest() {
        val g = gameMoving(Direction.UP)
        g.queueDirection(Direction.LEFT)
        g.restart()
        assertNull(g.pendingDirection)
    }
}
