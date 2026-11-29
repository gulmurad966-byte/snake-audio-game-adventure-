package com.snakeaudio.adventure.audio

/** Lower number = more important. Priorities 1-4 are never ducked. */
enum class SoundCategory(val priority: Int) {
    COLLISION(1),
    IMMEDIATE_DANGER(2),
    SAFE_DIRECTION(3),
    DANGER_WARNING(4),
    FOOD_LOCATION(5),
    UI(5),
    FOOD_COLLECT(6),
    MOVEMENT(7),
    AMBIENCE(8)
}

/**
 * Decides what may play and how much quieter lower-priority sounds get while something important is sounding.
 * Time is passed in by the caller so this class stays pure and testable.
 */
class PriorityManager {
    @Volatile private var criticalUntil = 0L
    @Volatile private var duckUntil = 0L

    fun reset() {
        criticalUntil = 0L
        duckUntil = 0L
    }

    /** During the critical hold after a collision or immediate danger, only equally critical sounds may start. */
    fun allows(category: SoundCategory, nowMs: Long): Boolean =
        category.priority <= 2 || nowMs >= criticalUntil

    fun notifyPlayed(category: SoundCategory, nowMs: Long) {
        when (category.priority) {
            1 -> hold(nowMs, critical = 2500L, duck = 2500L)
            2 -> hold(nowMs, critical = 300L, duck = 600L)
            3 -> hold(nowMs, critical = 0L, duck = 600L)
            4 -> hold(nowMs, critical = 0L, duck = 450L)
        }
    }

    /** Gain multiplier applied continuously by the mixer (ducking). Priorities 1-4 are never ducked. */
    fun gainFor(category: SoundCategory, nowMs: Long): Float {
        if (category.priority <= 4) return 1f
        if (nowMs >= duckUntil) return 1f
        return if (category == SoundCategory.AMBIENCE) 0.1f else 0.3f
    }

    private fun hold(now: Long, critical: Long, duck: Long) {
        if (critical > 0L) criticalUntil = maxOf(criticalUntil, now + critical)
        duckUntil = maxOf(duckUntil, now + duck)
    }
}
