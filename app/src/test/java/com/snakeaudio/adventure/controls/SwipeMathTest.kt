package com.snakeaudio.adventure.controls

import com.snakeaudio.adventure.game.Direction
import org.junit.Assert.*
import org.junit.Test

class SwipeMathTest {
    private fun game(dx: Float, dy: Float) = SwipeMath.classify(dx, dy, 32f, true)
    private fun menu(dx: Float, dy: Float) = SwipeMath.classify(dx, dy, 56f, false)

    @Test fun fingerDirectionIsTheScreenDirection() {
        assertEquals(Direction.LEFT, game(-60f, 0f))
        assertEquals(Direction.RIGHT, game(60f, 0f))
        assertEquals(Direction.UP, game(0f, -60f))
        assertEquals(Direction.DOWN, game(0f, 60f))
    }

    @Test fun diagonalMovementUsesTheDominantAxisInGameplay() {
        assertEquals(Direction.DOWN, game(40f, 50f))
        assertEquals(Direction.RIGHT, game(50f, 40f))
        assertEquals(Direction.UP, game(-40f, -50f))
        assertEquals(Direction.LEFT, game(-50f, -40f))
        assertEquals("tie goes to the horizontal axis", Direction.RIGHT, game(40f, 40f))
    }

    @Test fun smallMovementsAreIgnored() {
        assertNull(game(20f, 10f))
        assertNull(game(0f, -31f))
        assertEquals(Direction.RIGHT, game(32f, 0f))
    }

    @Test fun menusStillRequireAClearAxis() {
        assertNull(menu(60f, 58f))
        assertEquals(Direction.RIGHT, menu(80f, 40f))
        assertNull(menu(40f, 0f))
    }
}
