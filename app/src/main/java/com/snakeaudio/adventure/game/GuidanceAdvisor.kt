package com.snakeaudio.adventure.game

enum class Safety { FATAL_NOW, DANGEROUS, CLEAR }

data class DirectionAssessment(val relative: Relative, val steps: Int, val hazard: Hazard, val safety: Safety)

data class Guidance(
    val forward: DirectionAssessment,
    val left: DirectionAssessment,
    val right: DirectionAssessment,
    /** Best choice, or null when two choices are equally good. Never applied automatically. */
    val recommended: Relative?,
    val message: String,
    /** Short turn advice used inside warnings, e.g. "Turn left or right." */
    val turnAdvice: String
) {
    val leftSafe: Boolean get() = left.safety == Safety.CLEAR
    val rightSafe: Boolean get() = right.safety == Safety.CLEAR
    val forwardClear: Boolean get() = forward.safety == Safety.CLEAR
}

/**
 * Converts the raw [DangerReport] into advice the player can act on.
 * Forward is "clear" with at least 3 free cells ahead; a turn is "safe" with at least 2 free cells in that direction.
 * The player stays in control: this only describes and recommends.
 */
object GuidanceAdvisor {
    const val FORWARD_CLEAR_STEPS = 4
    const val TURN_SAFE_STEPS = 3

    fun advise(report: DangerReport): Guidance {
        val f = assess(report.forward, FORWARD_CLEAR_STEPS)
        val l = assess(report.left, TURN_SAFE_STEPS)
        val r = assess(report.right, TURN_SAFE_STEPS)
        val leftSafe = l.safety == Safety.CLEAR
        val rightSafe = r.safety == Safety.CLEAR

        val turnAdvice = when {
            leftSafe && rightSafe -> "Turn left or right."
            leftSafe -> "Turn left."
            rightSafe -> "Turn right."
            else -> "No safe turn."
        }

        if (f.safety == Safety.CLEAR) {
            val wallNote = if (report.forward.bodySteps == null && report.forward.wallSteps <= 6) {
                " Wall is ${report.forward.wallSteps} steps ahead."
            } else ""
            return Guidance(f, l, r, Relative.FORWARD, "Continue forward. Path is clear.$wallNote", turnAdvice)
        }

        val prefix = if (f.safety == Safety.FATAL_NOW) {
            "Stop. Forward path is dangerous."
        } else {
            "Forward path is closing. ${hazardName(f.hazard)} in ${f.steps} steps."
        }
        val (message, rec) = when {
            leftSafe && rightSafe -> {
                val better = when {
                    report.left.fatalSteps > report.right.fatalSteps -> Relative.LEFT
                    report.right.fatalSteps > report.left.fatalSteps -> Relative.RIGHT
                    else -> null
                }
                val extra = if (better != null) " ${name(better)} has more room." else ""
                "$prefix Both turns are safe.$extra" to better
            }
            leftSafe -> "$prefix Turn left. Right side is blocked." to Relative.LEFT
            rightSafe -> "$prefix Turn right. Left side is blocked." to Relative.RIGHT
            else -> {
                val best = listOf(f, l, r).maxByOrNull { it.steps }!!
                "$prefix No safe turn. Best option is ${name(best.relative).lowercase()}." to best.relative
            }
        }
        return Guidance(f, l, r, rec, message, turnAdvice)
    }

    private fun assess(d: DirectionDanger, clearSteps: Int): DirectionAssessment {
        val steps = d.fatalSteps
        val safety = when {
            steps <= 1 -> Safety.FATAL_NOW
            steps >= clearSteps -> Safety.CLEAR
            else -> Safety.DANGEROUS
        }
        return DirectionAssessment(d.relative, steps, d.hazard, safety)
    }

    private fun hazardName(h: Hazard) = if (h == Hazard.WALL) "Wall" else "Body"

    private fun name(r: Relative) = when (r) {
        Relative.FORWARD -> "Forward"
        Relative.LEFT -> "Left"
        Relative.RIGHT -> "Right"
    }

    /** One-line description of a direction for scan and status, e.g. "wall 4 steps". */
    fun describe(d: DirectionDanger): String {
        val body = d.bodySteps
        return when {
            body != null -> "body ${steps(body)}"
            else -> "wall ${steps(d.wallSteps)}"
        }
    }

    private fun steps(n: Int) = if (n == 1) "1 step" else "$n steps"
}
