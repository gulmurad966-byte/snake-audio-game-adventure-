package com.snakeaudio.adventure.audio

import com.snakeaudio.adventure.game.DangerReport
import com.snakeaudio.adventure.game.Direction
import com.snakeaudio.adventure.game.Hazard
import com.snakeaudio.adventure.game.Point
import com.snakeaudio.adventure.game.Relative
import com.snakeaudio.adventure.game.RelativePosition
import com.snakeaudio.adventure.game.relativePosition
import com.snakeaudio.adventure.settings.Sensitivity

data class DangerCue(
    val hazard: Hazard,
    val relative: Relative,
    val steps: Int,
    /** True when the very next move is fatal. */
    val critical: Boolean,
    /** 0..1, higher = closer / more urgent. */
    val urgency: Float,
    /** Where the danger is, in the snake head's frame of reference. */
    val position: RelativePosition,
    /** Size of the warning window (in steps) that produced this cue. */
    val threshold: Int
)

/**
 * Turns a [DangerReport] into the warnings that should sound this tick.
 *
 * Forward wall or body danger is announced every tick once it is inside the warning window. The window is
 * at least a few steps AND at least a fixed amount of TIME, so the player keeps enough reaction time at any speed
 * (about 4 seconds on Medium, enough to hear the warning, decide, and swipe). Wall and body sensitivity are separate.
 * Side (left/right) body danger is reported once, when it newly appears, so running alongside the body
 * does not produce constant warnings. Walls at the sides are never announced automatically (use Scan).
 */
class WarningPlanner {
    private val sideActive = mutableMapOf(Relative.LEFT to false, Relative.RIGHT to false)

    fun reset() {
        sideActive[Relative.LEFT] = false
        sideActive[Relative.RIGHT] = false
    }

    fun plan(
        report: DangerReport,
        head: Point,
        heading: Direction,
        wallSensitivity: Sensitivity,
        bodySensitivity: Sensitivity,
        tickIntervalMs: Long
    ): List<DangerCue> {
        val cues = ArrayList<DangerCue>(3)

        val f = report.forward
        val sens = if (f.hazard == Hazard.WALL) wallSensitivity else bodySensitivity
        val threshold = forwardThreshold(sens, tickIntervalMs)
        val steps = f.fatalSteps
        if (steps <= threshold) {
            val cell = f.bodyCell
            val position = if (f.hazard == Hazard.BODY && cell != null) {
                relativePosition(head, heading, cell)
            } else {
                RelativePosition(steps, 0)
            }
            val urgency = (1f - (steps - 1).toFloat() / threshold).coerceIn(0f, 1f)
            cues.add(DangerCue(f.hazard, Relative.FORWARD, steps, steps == 1, urgency, position, threshold))
        }

        val sideThreshold = sideThreshold(bodySensitivity)
        for (rel in listOf(Relative.LEFT, Relative.RIGHT)) {
            val d = report.of(rel)
            val body = d.bodySteps
            val cell = d.bodyCell
            val active = sideThreshold > 0 && body != null && cell != null && body <= sideThreshold
            val wasActive = sideActive[rel] == true
            if (active && !wasActive && body != null && cell != null) {
                cues.add(
                    DangerCue(
                        Hazard.BODY, rel, body, body == 1,
                        if (body == 1) 0.8f else 0.5f,
                        relativePosition(head, heading, cell),
                        sideThreshold
                    )
                )
            }
            sideActive[rel] = active
        }
        return cues
    }

    companion object {
        fun forwardThreshold(sensitivity: Sensitivity, tickIntervalMs: Long): Int {
            val (leadMs, minSteps) = when (sensitivity) {
                Sensitivity.LOW -> 2500L to 3
                Sensitivity.MEDIUM -> 4000L to 4
                Sensitivity.HIGH -> 6000L to 5
            }
            val interval = tickIntervalMs.coerceAtLeast(1L)
            val byTime = ((leadMs + interval - 1) / interval).toInt()
            return maxOf(minSteps, byTime).coerceAtMost(12)
        }

        fun sideThreshold(sensitivity: Sensitivity): Int = when (sensitivity) {
            Sensitivity.LOW -> 0
            Sensitivity.MEDIUM -> 1
            Sensitivity.HIGH -> 2
        }
    }
}
