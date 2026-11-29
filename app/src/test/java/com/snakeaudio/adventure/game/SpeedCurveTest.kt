package com.snakeaudio.adventure.game

import org.junit.Assert.*
import org.junit.Test

class SpeedCurveTest {
    private fun ms(d: Difficulty = Difficulty.NORMAL, m: GameMode = GameMode.CLASSIC, s: GameSpeed = GameSpeed.NORMAL, level: Int = 1) =
        SpeedCurve.intervalMs(GameConfig(difficulty = d, mode = m, speed = s), level)

    @Test fun normalClassicStartsAroundOneSecondPerStep() {
        assertEquals(1100L, ms())
        assertTrue(ms(m = GameMode.AUDIO_3D) in 1000L..1200L)
    }

    @Test fun regressionPlayerHasTimeToReactAtStart() {
        // The first version started at 320 ms/step: wall reached in ~3 s. Require >= 10 s from the centre.
        val c = GameConfig()
        val steps = c.width - c.width / 2
        assertTrue(steps * SpeedCurve.intervalMs(c, 1) >= 10_000L)
    }

    @Test fun easyIsSlowerAndAdvancedIsFasterThanNormal() {
        assertTrue(ms(Difficulty.EASY) > ms(Difficulty.NORMAL))
        assertTrue(ms(Difficulty.ADVANCED) < ms(Difficulty.NORMAL))
        assertTrue(ms(Difficulty.EASY) >= 1300L)
    }

    @Test fun gameSpeedSettingAdjustsTheStep() {
        assertTrue(ms(s = GameSpeed.VERY_SLOW) > ms(s = GameSpeed.SLOW))
        assertTrue(ms(s = GameSpeed.SLOW) > ms(s = GameSpeed.NORMAL))
        assertTrue(ms(s = GameSpeed.FAST) < ms(s = GameSpeed.NORMAL))
    }

    @Test fun practiceIsVerySlow() {
        assertEquals(SpeedCurve.PRACTICE_BASE_MS, ms(m = GameMode.PRACTICE))
        assertTrue(ms(m = GameMode.PRACTICE, level = 50) == ms(m = GameMode.PRACTICE, level = 1))
    }

    @Test fun speedNeverDecreasesAsLevelsRiseAndStepsAreGradual() {
        for (d in Difficulty.values()) for (m in GameMode.values()) {
            var prev = Long.MAX_VALUE
            for (level in 1..40) {
                val t = ms(d, m, level = level)
                assertTrue("$d $m level $level got faster than previous? $t > $prev", t <= prev)
                if (prev != Long.MAX_VALUE) {
                    assertTrue("$d $m level $level too abrupt", t.toDouble() / prev >= 0.85)
                }
                prev = t
            }
        }
    }

    @Test fun neverFasterThanTheModeFloor() {
        for (m in GameMode.values()) {
            if (m == GameMode.PRACTICE) continue
            val t = SpeedCurve.intervalMs(GameConfig(difficulty = Difficulty.ADVANCED, mode = m, speed = GameSpeed.FAST), 500)
            assertEquals(m.floorMs, t)
        }
    }

    @Test fun levelsOneToFourFollowTheRequestedTargets() {
        assertEquals(listOf(1100L, 950L, 850L, 750L), (1..4).map { ms(level = it) })
    }
}
