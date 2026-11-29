package com.snakeaudio.adventure.game

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class SnakeGameTest {

    private val config = GameConfig(width = 10, height = 10)

    private fun game(seed: Int = 1) = SnakeGame(config, Random(seed))

    private fun running(snake: List<Point>, heading: Direction, food: Point? = Point(0, 0), eaten: Int = 0): SnakeGame {
        val g = game()
        g.restore(snake, heading, food, foodEaten = eaten)
        return g
    }

    @Test fun startsReadyAndDoesNotMoveUntilStarted() {
        val g = game()
        val head = g.head
        assertEquals(GameStatus.READY, g.status)
        assertEquals(StepResult.Ignored, g.step())
        assertEquals(head, g.head)
    }

    @Test fun movesInAllFourDirections() {
        val g = running(listOf(Point(5, 5), Point(4, 5), Point(3, 5)), Direction.RIGHT)
        g.step(); assertEquals(Point(6, 5), g.head)
        g.queueDirection(Direction.DOWN); g.step(); assertEquals(Point(6, 6), g.head)
        g.queueDirection(Direction.LEFT); g.step(); assertEquals(Point(5, 6), g.head)
        g.queueDirection(Direction.UP); g.step(); assertEquals(Point(5, 5), g.head)
    }

    @Test fun cannotReverseDirectly() {
        val g = running(listOf(Point(5, 5), Point(4, 5), Point(3, 5)), Direction.RIGHT)
        assertFalse(g.queueDirection(Direction.LEFT))
        assertFalse(g.queueDirection(Direction.RIGHT))
        g.step()
        assertEquals(GameStatus.RUNNING, g.status)
        assertEquals(Point(6, 5), g.head)
    }

    @Test fun latestValidDirectionWinsWhenSwipesComeFasterThanTheTick() {
        val g = running(listOf(Point(5, 5), Point(4, 5), Point(3, 5)), Direction.RIGHT)
        assertTrue(g.queueDirection(Direction.UP))
        assertTrue("DOWN is a valid turn from RIGHT and replaces the older UP", g.queueDirection(Direction.DOWN))
        assertEquals(Direction.DOWN, g.pendingDirection)
        assertEquals(StepResult.Moved(Point(5, 6)), g.step())
        assertEquals(GameStatus.RUNNING, g.status)
    }

    @Test fun eatingFoodGrowsAndScores() {
        val g = running(listOf(Point(5, 5), Point(4, 5), Point(3, 5)), Direction.RIGHT, food = Point(6, 5))
        val r = g.step()
        assertTrue(r is StepResult.AteFood)
        assertEquals(4, g.length)
        assertEquals(config.pointsPerFood, g.score)
        assertEquals(1, g.foodEaten)
        assertNotNull(g.food)
        assertFalse(g.food in g.snake)
    }

    @Test fun normalMoveKeepsLength() {
        val g = running(listOf(Point(5, 5), Point(4, 5), Point(3, 5)), Direction.RIGHT)
        g.step()
        assertEquals(3, g.length)
        assertEquals(listOf(Point(6, 5), Point(5, 5), Point(4, 5)), g.snake)
    }

    @Test fun wallCollisionOnEverySide() {
        val cases = listOf(
            Triple(listOf(Point(9, 5), Point(8, 5)), Direction.RIGHT, null),
            Triple(listOf(Point(0, 5), Point(1, 5)), Direction.LEFT, null),
            Triple(listOf(Point(5, 0), Point(5, 1)), Direction.UP, null),
            Triple(listOf(Point(5, 9), Point(5, 8)), Direction.DOWN, null)
        )
        for ((snake, dir, _) in cases) {
            val g = running(snake, dir)
            val r = g.step()
            assertEquals(StepResult.Died(DeathCause.WALL, 0), r)
            assertEquals(GameStatus.GAME_OVER, g.status)
            assertEquals(DeathCause.WALL, g.deathCause)
        }
    }

    @Test fun bodyCollisionIsDetectedAndDistinctFromWall() {
        val g = running(
            listOf(Point(3, 3), Point(3, 4), Point(4, 4), Point(4, 3), Point(4, 2)),
            Direction.UP
        )
        assertTrue(g.queueDirection(Direction.RIGHT))
        assertEquals(StepResult.Died(DeathCause.BODY, 0), g.step())
        assertEquals(DeathCause.BODY, g.deathCause)
    }

    @Test fun movingIntoVacatingTailCellIsLegal() {
        // 2x2 loop: head (2,2), tail (3,2). Heading UP, turning RIGHT enters the tail cell.
        val g = running(listOf(Point(2, 2), Point(2, 3), Point(3, 3), Point(3, 2)), Direction.UP)
        assertTrue(g.queueDirection(Direction.RIGHT))
        assertEquals(StepResult.Moved(Point(3, 2)), g.step())
        assertEquals(GameStatus.RUNNING, g.status)
        assertEquals(4, g.length)
    }

    @Test fun snakeCanChaseItsOwnTailAroundALoop() {
        val g = running(listOf(Point(3, 2), Point(2, 2), Point(2, 3), Point(3, 3)), Direction.RIGHT)
        // head (3,2) heading RIGHT came from (2,2); turn DOWN -> (3,3) is the tail: legal.
        assertTrue(g.queueDirection(Direction.DOWN))
        assertEquals(StepResult.Moved(Point(3, 3)), g.step())
        // Now snake is (3,3),(3,2),(2,2),(2,3). Heading DOWN; turn LEFT -> (2,3) is the new tail: legal.
        assertTrue(g.queueDirection(Direction.LEFT))
        assertEquals(StepResult.Moved(Point(2, 3)), g.step())
        // Snake is (2,3),(3,3),(3,2),(2,2). Heading LEFT; turn UP -> (2,2) is the tail: legal again.
        assertTrue(g.queueDirection(Direction.UP))
        assertEquals(StepResult.Moved(Point(2, 2)), g.step())
        assertEquals(GameStatus.RUNNING, g.status)
    }

    @Test fun foodNeverSpawnsOnSnake() {
        for (seed in 0 until 300) {
            val g = SnakeGame(config, Random(seed))
            val f = g.food!!
            assertFalse(f in g.snake)
            assertTrue(f.x in 0 until config.width && f.y in 0 until config.height)
        }
    }

    @Test fun completelyFilledGridEndsInWinWithoutCrashing() {
        val small = GameConfig(width = 6, height = 6)
        val g = SnakeGame(small, Random(1))
        val order = buildList {
            for (y in 0 until 6) {
                val xs: IntProgression = if (y % 2 == 0) 0..5 else 5 downTo 0
                for (x in xs) add(Point(x, y))
            }
        }
        // Tail is order[0]; head is order[34]; the last cell (0,5) holds the food.
        g.restore(order.take(35).reversed(), Direction.LEFT, order[35])
        val r = g.step()
        assertTrue(r is StepResult.Won)
        assertEquals(GameStatus.WON, g.status)
        assertNull(g.food)
        assertEquals(36, g.length)
        assertEquals(StepResult.Ignored, g.step())
    }

    @Test fun levelIncreasesAfterEnoughFood() {
        val per = config.mode.foodPerLevel
        val g = running(
            listOf(Point(5, 5), Point(4, 5), Point(3, 5)), Direction.RIGHT,
            food = Point(6, 5), eaten = per - 1
        )
        assertEquals(1, g.level)
        val r = g.step() as StepResult.AteFood
        assertTrue(r.levelUp)
        assertEquals(2, g.level)
    }

    @Test fun pauseStopsMovementAndResumeContinues() {
        val g = running(listOf(Point(5, 5), Point(4, 5), Point(3, 5)), Direction.RIGHT)
        g.pause()
        assertEquals(GameStatus.PAUSED, g.status)
        assertEquals(StepResult.Ignored, g.step())
        assertEquals(Point(5, 5), g.head)
        g.resume()
        assertEquals(Point(6, 5), (g.step() as StepResult.Moved).head)
    }

    @Test fun restartResetsEverything() {
        val g = running(listOf(Point(9, 5), Point(8, 5)), Direction.RIGHT)
        g.step()
        assertEquals(GameStatus.GAME_OVER, g.status)
        g.restart()
        assertEquals(GameStatus.RUNNING, g.status)
        assertEquals(0, g.score)
        assertEquals(config.initialLength, g.length)
        assertNull(g.deathCause)
        assertEquals(Direction.RIGHT, g.heading)
    }

    @Test fun directionInputIgnoredWhenNotRunning() {
        val g = game()
        assertFalse(g.queueDirection(Direction.UP))
        g.start(); g.pause()
        assertFalse(g.queueDirection(Direction.UP))
    }
    @Test fun practiceModeBumpsInsteadOfDying() {
        val g = SnakeGame(GameConfig(width = 10, height = 10, mode = GameMode.PRACTICE), Random(1))
        g.restore(listOf(Point(9, 5), Point(8, 5)), Direction.RIGHT, Point(0, 0))
        assertEquals(StepResult.Bumped(DeathCause.WALL), g.step())
        assertEquals(GameStatus.RUNNING, g.status)
        assertEquals(Point(9, 5), g.head)
        assertTrue(g.queueDirection(Direction.UP))
        assertTrue(g.step() is StepResult.Moved)
    }
}
