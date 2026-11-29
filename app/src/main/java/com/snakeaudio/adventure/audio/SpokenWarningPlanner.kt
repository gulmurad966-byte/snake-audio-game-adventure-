package com.snakeaudio.adventure.audio

import com.snakeaudio.adventure.game.Guidance
import com.snakeaudio.adventure.game.Hazard
import com.snakeaudio.adventure.game.Relative

data class SpokenWarning(val text: String, val critical: Boolean)

/**
 * Chooses WHAT to say about danger and WHEN, so speech helps without becoming chatter.
 * A forward warning is spoken when it first enters the warning window and again at 3, 2 and 1 steps.
 * The one-step warning is critical and also names the safe turn (when safe guidance is on).
 */
class SpokenWarningPlanner {
    private var lastHazard: Hazard? = null
    private var lastSteps = Int.MAX_VALUE

    fun reset() {
        lastHazard = null
        lastSteps = Int.MAX_VALUE
    }

    fun plan(cues: List<DangerCue>, guidance: Guidance, safeGuidance: Boolean): List<SpokenWarning> {
        val out = ArrayList<SpokenWarning>(2)
        val forward = cues.firstOrNull { it.relative == Relative.FORWARD }

        if (forward == null) {
            reset()
        } else {
            val firstEntry = lastHazard != forward.hazard || lastSteps == Int.MAX_VALUE
            val changed = forward.steps != lastSteps
            val worthSaying = firstEntry || (changed && forward.steps <= 3)
            if (worthSaying) out.add(forwardMessage(forward, guidance, safeGuidance))
            lastHazard = forward.hazard
            lastSteps = forward.steps
        }

        for (c in cues) {
            if (c.relative == Relative.LEFT) out.add(SpokenWarning("Left turn is unsafe.", false))
            if (c.relative == Relative.RIGHT) out.add(SpokenWarning("Right turn is unsafe.", false))
        }
        return out
    }

    private fun forwardMessage(c: DangerCue, g: Guidance, safeGuidance: Boolean): SpokenWarning {
        val advice = if (safeGuidance) g.turnAdvice else "Turn now."
        val n = AudioRules.word(c.steps)
        return when (c.hazard) {
            Hazard.WALL -> when {
                c.steps <= 1 -> SpokenWarning("Warning. Wall ahead. $advice", true)
                c.steps == 2 -> SpokenWarning("Wall is two steps ahead.", false)
                else -> SpokenWarning("Wall is $n steps ahead.", false)
            }
            Hazard.BODY -> when {
                c.steps <= 1 -> SpokenWarning("Warning. Your body is directly ahead. $advice", true)
                c.steps == 2 -> SpokenWarning("Body danger two steps ahead.", false)
                else -> SpokenWarning("Body danger ahead, $n steps.", false)
            }
        }
    }
}
