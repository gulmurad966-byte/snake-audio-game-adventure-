package com.snakeaudio.adventure.audio

import com.snakeaudio.adventure.game.DangerPredictor
import com.snakeaudio.adventure.game.Direction
import com.snakeaudio.adventure.game.GuidanceAdvisor
import com.snakeaudio.adventure.game.Point
import com.snakeaudio.adventure.settings.Sensitivity
import org.junit.Assert.*
import org.junit.Test

class SpokenWarningPlannerTest {
    private val cuePlanner = WarningPlanner()
    private val speech = SpokenWarningPlanner()

    private fun say(snake: List<Point>, heading: Direction, safeGuidance: Boolean = true): List<SpokenWarning> {
        val report = DangerPredictor.predict(20, 15, snake, heading, null)
        val cues = cuePlanner.plan(report, snake.first(), heading, Sensitivity.MEDIUM, Sensitivity.MEDIUM, 1100)
        return speech.plan(cues, GuidanceAdvisor.advise(report), safeGuidance)
    }

    private fun horizontal(x: Int) = listOf(Point(x, 7), Point(x - 1, 7), Point(x - 2, 7))

    @Test fun speaksWhenWarningWindowIsEnteredThenStaysQuietUntilItMatters() {
        assertEquals("Wall is four steps ahead.", say(horizontal(16), Direction.RIGHT).single().text)
        assertTrue("same distance again: silent", say(horizontal(16), Direction.RIGHT).isEmpty())
        assertEquals("Wall is three steps ahead.", say(horizontal(17), Direction.RIGHT).single().text)
        assertEquals("Wall is two steps ahead.", say(horizontal(18), Direction.RIGHT).single().text)
    }

    @Test fun immediateWarningIsCriticalAndNamesTheTurn() {
        val w = say(horizontal(19), Direction.RIGHT).single()
        assertTrue(w.critical)
        assertEquals("Warning. Wall ahead. Turn left or right.", w.text)
    }

    @Test fun withoutSafeGuidanceItSaysTurnNow() {
        val w = say(horizontal(19), Direction.RIGHT, safeGuidance = false).single()
        assertEquals("Warning. Wall ahead. Turn now.", w.text)
    }

    @Test fun nothingIsSpokenWhenSafe() {
        assertTrue(say(horizontal(5), Direction.RIGHT).isEmpty())
    }

    @Test fun sideBodyDangerIsSpokenOnce() {
        val side = listOf(Point(5, 5), Point(5, 4), Point(6, 4), Point(6, 5), Point(6, 6))
        val first = say(side, Direction.DOWN)
        assertTrue(first.any { it.text == "Left turn is unsafe." })
        assertTrue(say(side, Direction.DOWN).none { it.text == "Left turn is unsafe." })
    }
}
