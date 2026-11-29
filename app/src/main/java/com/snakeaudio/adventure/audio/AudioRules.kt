package com.snakeaudio.adventure.audio

import com.snakeaudio.adventure.game.RelativePosition
import com.snakeaudio.adventure.settings.BeaconRate
import kotlin.math.abs
import kotlin.math.roundToLong

object AudioRules {
    /** Food beacon repeats faster as the snake gets closer (distance = Manhattan cells). */
    fun beaconIntervalMs(distance: Int, rate: BeaconRate = BeaconRate.NORMAL): Long {
        val base = (700L + 100L * distance.coerceAtLeast(0)).coerceAtMost(2400L)
        return (base * rate.factor).roundToLong().coerceAtLeast(350L)
    }

    fun describeRelative(p: RelativePosition): String {
        val parts = ArrayList<String>(2)
        if (p.ahead > 0) parts.add("ahead") else if (p.ahead < 0) parts.add("behind")
        if (p.right > 0) parts.add("to your right") else if (p.right < 0) parts.add("to your left")
        return if (parts.isEmpty()) "right here" else parts.joinToString(" and ")
    }

    /** "Food is ahead and to your right, 7 steps away." */
    fun describeFood(p: RelativePosition): String {
        val steps = manhattan(p)
        return "${describeRelative(p)}, $steps ${if (steps == 1) "step" else "steps"} away"
    }

    fun manhattan(p: RelativePosition): Int = abs(p.ahead) + abs(p.right)

    private val WORDS = arrayOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve"
    )

    fun word(n: Int): String = if (n in WORDS.indices) WORDS[n] else n.toString()
}
