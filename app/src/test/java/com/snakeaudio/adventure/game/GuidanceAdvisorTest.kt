package com.snakeaudio.adventure.game

import org.junit.Assert.*
import org.junit.Test

class GuidanceAdvisorTest {
    private fun advise(snake: List<Point>, heading: Direction) =
        GuidanceAdvisor.advise(DangerPredictor.predict(20, 15, snake, heading, null))

    private fun horizontal(x: Int, y: Int) = listOf(Point(x, y), Point(x - 1, y), Point(x - 2, y))

    @Test fun openFieldSaysContinueForward() {
        val g = advise(horizontal(10, 7), Direction.RIGHT)
        assertEquals("Continue forward. Path is clear.", g.message)
        assertEquals(Relative.FORWARD, g.recommended)
        assertEquals("Turn left or right.", g.turnAdvice)
        assertTrue(g.forwardClear && g.leftSafe && g.rightSafe)
    }

    @Test fun wallClosingWithBothTurnsOpenSaysBothTurnsAreSafe() {
        val g = advise(horizontal(18, 7), Direction.RIGHT) // wall 2 steps ahead
        assertEquals(Safety.DANGEROUS, g.forward.safety)
        assertEquals("Forward path is closing. Wall in 2 steps. Both turns are safe.", g.message)
        assertNull("equal room both sides: no recommendation", g.recommended)
    }

    @Test fun immediateWallSaysStop() {
        val g = advise(horizontal(19, 7), Direction.RIGHT)
        assertEquals(Safety.FATAL_NOW, g.forward.safety)
        assertTrue(g.message.startsWith("Stop. Forward path is dangerous."))
    }

    @Test fun blockedLeftRecommendsRightWhenForwardIsClosing() {
        val g = advise(horizontal(18, 1), Direction.RIGHT) // wall ahead in 2, wall above in 2
        assertFalse(g.leftSafe)
        assertTrue(g.rightSafe)
        assertEquals(Relative.RIGHT, g.recommended)
        assertTrue(g.message.contains("Turn right. Left side is blocked."))
    }

    @Test fun turnAdviceNamesOnlyTheSafeSide() {
        val g = advise(horizontal(10, 1), Direction.RIGHT) // forward clear, left (up) blocked
        assertEquals("Turn right.", g.turnAdvice)
    }

    @Test fun bodyAheadIsReportedAsBody() {
        val loop = listOf(
            Point(5, 5), Point(4, 5), Point(4, 4), Point(5, 4), Point(6, 4), Point(7, 4),
            Point(7, 5), Point(7, 6), Point(7, 7)
        )
        val g = advise(loop, Direction.RIGHT)
        assertEquals(Hazard.BODY, g.forward.hazard)
        assertEquals(Safety.DANGEROUS, g.forward.safety)
        assertTrue(g.message.contains("Body in 2 steps"))
    }

    @Test fun vacatingTailDoesNotMakeATurnUnsafe() {
        val snake = listOf(Point(2, 2), Point(2, 3), Point(3, 3), Point(3, 2))
        val g = advise(snake, Direction.UP)
        assertEquals(Safety.CLEAR, g.right.safety)
    }
}
