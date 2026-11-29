package com.snakeaudio.adventure.audio

import com.snakeaudio.adventure.game.DangerPredictor
import com.snakeaudio.adventure.game.Direction
import com.snakeaudio.adventure.game.Hazard
import com.snakeaudio.adventure.game.Point
import com.snakeaudio.adventure.game.Relative
import com.snakeaudio.adventure.game.RelativePosition
import com.snakeaudio.adventure.settings.Sensitivity
import org.junit.Assert.*
import org.junit.Test

class WarningPlannerTest {
    private fun plan(
        planner: WarningPlanner, snake: List<Point>, heading: Direction,
        wall: Sensitivity = Sensitivity.MEDIUM, body: Sensitivity = Sensitivity.MEDIUM, interval: Long = 1100
    ): List<DangerCue> {
        val report = DangerPredictor.predict(20, 15, snake, heading, null)
        return planner.plan(report, snake.first(), heading, wall, body, interval)
    }

    private fun horizontal(x: Int, y: Int) = listOf(Point(x, y), Point(x - 1, y), Point(x - 2, y))

    @Test fun noWarningWhenPathIsFarFromWall() {
        assertTrue(plan(WarningPlanner(), horizontal(5, 7), Direction.RIGHT).isEmpty())
    }

    @Test fun wallWarningInsideWindow() {
        val cues = plan(WarningPlanner(), horizontal(17, 7), Direction.RIGHT) // wallSteps = 3, window = 4
        assertEquals(1, cues.size)
        val c = cues[0]
        assertEquals(Hazard.WALL, c.hazard)
        assertEquals(Relative.FORWARD, c.relative)
        assertEquals(3, c.steps)
        assertEquals(4, c.threshold)
        assertFalse(c.critical)
        assertEquals(RelativePosition(3, 0), c.position)
        assertEquals(0.5f, c.urgency, 1e-4f)
    }

    @Test fun urgencyRisesAsWallGetsCloser() {
        val a = plan(WarningPlanner(), horizontal(16, 7), Direction.RIGHT)[0].urgency
        val b = plan(WarningPlanner(), horizontal(18, 7), Direction.RIGHT)[0].urgency
        assertTrue(b > a)
    }

    @Test fun immediateWallIsCritical() {
        val c = plan(WarningPlanner(), horizontal(19, 7), Direction.RIGHT)[0]
        assertTrue(c.critical)
        assertEquals(1, c.steps)
        assertEquals(1f, c.urgency, 1e-4f)
    }

    @Test fun warningWindowGrowsWithSensitivityAndWhenGameGetsFaster() {
        assertEquals(4, WarningPlanner.forwardThreshold(Sensitivity.MEDIUM, 1100))
        assertEquals(3, WarningPlanner.forwardThreshold(Sensitivity.LOW, 1100))
        assertEquals(6, WarningPlanner.forwardThreshold(Sensitivity.HIGH, 1100))
        assertEquals(12, WarningPlanner.forwardThreshold(Sensitivity.MEDIUM, 100)) // capped
        assertTrue(
            WarningPlanner.forwardThreshold(Sensitivity.HIGH, 500) > WarningPlanner.forwardThreshold(Sensitivity.LOW, 500)
        )
    }

    @Test fun warningGivesAtLeastTwoAndAHalfSecondsAtEveryLevel() {
        for (interval in listOf(1100L, 950L, 750L, 600L, 450L, 405L)) {
            val steps = WarningPlanner.forwardThreshold(Sensitivity.LOW, interval)
            assertTrue("interval $interval: ${steps * interval} ms", steps * interval >= 2500L)
        }
    }

    @Test fun wallAndBodySensitivityAreIndependent() {
        val atFive = horizontal(15, 7) // wallSteps = 5
        assertTrue(plan(WarningPlanner(), atFive, Direction.RIGHT, wall = Sensitivity.LOW).isEmpty())
        assertEquals(1, plan(WarningPlanner(), atFive, Direction.RIGHT, wall = Sensitivity.HIGH).size)
    }

    private val loopSnake = listOf(
        Point(5, 5), Point(4, 5), Point(4, 4), Point(5, 4), Point(6, 4), Point(7, 4),
        Point(7, 5), Point(7, 6), Point(7, 7)
    )

    @Test fun forwardBodyWarningPointsAtTheBodySegment() {
        val cues = plan(WarningPlanner(), loopSnake, Direction.RIGHT)
        val f = cues.first { it.relative == Relative.FORWARD }
        assertEquals(Hazard.BODY, f.hazard)
        assertEquals(2, f.steps)
        assertEquals(RelativePosition(2, 0), f.position)
    }

    private val sideSnake = listOf(Point(5, 5), Point(5, 4), Point(6, 4), Point(6, 5), Point(6, 6))

    @Test fun sideBodyWarningIsPositionedOnTheCorrectSide() {
        val left = plan(WarningPlanner(), sideSnake, Direction.DOWN).first { it.relative == Relative.LEFT }
        assertEquals(Hazard.BODY, left.hazard)
        assertEquals(RelativePosition(0, -1), left.position)
        assertTrue(left.critical)
    }

    @Test fun sideWarningsAreEdgeTriggered() {
        val planner = WarningPlanner()
        assertTrue(plan(planner, sideSnake, Direction.DOWN).any { it.relative == Relative.LEFT })
        assertFalse("same situation next tick stays silent", plan(planner, sideSnake, Direction.DOWN).any { it.relative == Relative.LEFT })
        plan(planner, horizontal(5, 7), Direction.RIGHT) // danger gone
        assertTrue("reappears -> warns again", plan(planner, sideSnake, Direction.DOWN).any { it.relative == Relative.LEFT })
    }

    @Test fun lowBodySensitivityHasNoSideWarnings() {
        val cues = plan(WarningPlanner(), sideSnake, Direction.DOWN, body = Sensitivity.LOW)
        assertTrue(cues.none { it.relative != Relative.FORWARD })
    }

    @Test fun vacatingTailProducesNoWarning() {
        val snake = listOf(Point(2, 2), Point(2, 3), Point(3, 3), Point(3, 2))
        val cues = plan(WarningPlanner(), snake, Direction.UP)
        assertTrue(cues.none { it.relative == Relative.RIGHT })
    }
}
