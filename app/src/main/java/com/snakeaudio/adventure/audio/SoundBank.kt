package com.snakeaudio.adventure.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

enum class SoundId {
    FOOD_BEACON, FOOD_EAT, MOVE_1, MOVE_2, MOVE_3,
    WALL_WARN, WALL_WARN_CRITICAL, BODY_WARN, BODY_WARN_CRITICAL,
    WALL_CRASH, BODY_CRASH, GAME_OVER, LEVEL_UP,
    UI_CLICK, SCAN_CLEAR, TEST_TONE, AMBIENCE,
    WALL_HUM, LOCKED_ON, WHOOSH
}

/**
 * All sounds are synthesized in code at start-up, so the APK needs no audio asset files and the
 * game works fully offline. Every buffer is mono; spatialization happens in the mixer.
 *
 * Sound identities (so they can be told apart without sight):
 *  food beacon  - bright two-note "bloop" (880 -> 1175 Hz), pleasant
 *  wall danger  - low hollow buzz (~190 Hz, odd harmonics)
 *  body danger  - higher rasping rattle (~430 Hz with fast tremolo)
 *  wall crash   - deep thud + low rumble
 *  body crash   - crackle bursts + descending squelch
 */
class SoundBank(val sampleRate: Int) {
    private val cache = HashMap<SoundId, FloatArray>()

    @Synchronized
    fun get(id: SoundId): FloatArray = cache.getOrPut(id) { generate(id) }

    fun preload() {
        SoundId.values().forEach { get(it) }
    }

    private fun generate(id: SoundId): FloatArray {
        val saw = floatArrayOf(1f, 0.5f, 0.3f, 0.2f)
        val square = floatArrayOf(1f, 0f, 0.33f, 0f, 0.2f)
        val out: FloatArray = when (id) {
            SoundId.FOOD_BEACON -> blank(0.17f).also {
                note(it, 0f, 0.07f, 880f, amp = 0.5f, harmonics = floatArrayOf(1f, 0.35f, 0.15f))
                note(it, 0.07f, 0.10f, 1175f, amp = 0.5f, harmonics = floatArrayOf(1f, 0.35f, 0.15f))
            }
            SoundId.FOOD_EAT -> blank(0.36f).also {
                note(it, 0f, 0.09f, 660f, amp = 0.55f, harmonics = floatArrayOf(1f, 0.4f))
                note(it, 0.09f, 0.09f, 880f, amp = 0.55f, harmonics = floatArrayOf(1f, 0.4f))
                note(it, 0.18f, 0.18f, 1320f, amp = 0.55f, harmonics = floatArrayOf(1f, 0.4f), decay = 8f)
            }
            SoundId.MOVE_1 -> noiseBurst(0.05f, 1400f, 0.45f, 11)
            SoundId.MOVE_2 -> noiseBurst(0.05f, 1700f, 0.45f, 22)
            SoundId.MOVE_3 -> noiseBurst(0.055f, 1200f, 0.45f, 33)
            SoundId.WALL_WARN -> blank(0.18f).also { note(it, 0f, 0.17f, 190f, amp = 0.6f, harmonics = square) }
            SoundId.WALL_WARN_CRITICAL -> blank(0.22f).also {
                note(it, 0f, 0.09f, 240f, amp = 0.75f, harmonics = square)
                note(it, 0.12f, 0.09f, 240f, amp = 0.75f, harmonics = square)
            }
            SoundId.BODY_WARN -> blank(0.19f).also {
                note(it, 0f, 0.18f, 430f, amp = 0.5f, harmonics = saw, tremHz = 28f, tremDepth = 0.6f)
                note(it, 0f, 0.18f, 606f, amp = 0.18f, tremHz = 28f, tremDepth = 0.6f)
            }
            SoundId.BODY_WARN_CRITICAL -> blank(0.25f).also {
                for (k in 0 until 3) note(it, k * 0.085f, 0.07f, 580f, amp = 0.7f, harmonics = saw)
            }
            SoundId.WALL_CRASH -> blank(0.55f).also {
                note(it, 0f, 0.5f, 110f, 45f, amp = 0.9f, decay = 6f)
                addNoise(it, 0f, 0.25f, 0.8f, 400f, decay = 14f, rng = Random(5))
            }
            SoundId.BODY_CRASH -> blank(0.65f).also {
                for (k in 0 until 3) addNoise(it, k * 0.09f, 0.08f, 0.7f, 2500f, decay = 9f, rng = Random(7 + k))
                note(it, 0.1f, 0.5f, 420f, 90f, amp = 0.5f, harmonics = floatArrayOf(1f, 0.6f, 0.4f), decay = 3f)
            }
            SoundId.GAME_OVER -> blank(1.2f).also {
                val freqs = floatArrayOf(440f, 370f, 311f, 262f)
                for (k in freqs.indices) {
                    note(it, k * 0.24f, if (k == freqs.size - 1) 0.45f else 0.28f, freqs[k],
                        amp = 0.55f, harmonics = floatArrayOf(1f, 0f, 0.11f), decay = 2f)
                }
            }
            SoundId.LEVEL_UP -> blank(0.55f).also {
                val freqs = floatArrayOf(523f, 659f, 784f, 1047f)
                for (k in freqs.indices) {
                    note(it, k * 0.09f, if (k == freqs.size - 1) 0.2f else 0.12f, freqs[k],
                        amp = 0.5f, harmonics = floatArrayOf(1f, 0.3f))
                }
            }
            SoundId.UI_CLICK -> blank(0.04f).also { note(it, 0f, 0.035f, 1000f, amp = 0.4f) }
            SoundId.SCAN_CLEAR -> blank(0.1f).also { note(it, 0f, 0.09f, 740f, amp = 0.35f) }
            SoundId.TEST_TONE -> blank(0.45f).also {
                note(it, 0f, 0.45f, 660f, amp = 0.5f, harmonics = floatArrayOf(1f, 0.3f, 0.15f))
            }
            SoundId.AMBIENCE -> ambience()
            SoundId.WALL_HUM -> wallHum()
            SoundId.LOCKED_ON -> blank(0.3f).also {
                note(it, 0f, 0.1f, 1568f, amp = 0.5f, harmonics = floatArrayOf(1f, 0.2f), decay = 4f)
                note(it, 0.1f, 0.2f, 2093f, amp = 0.5f, harmonics = floatArrayOf(1f, 0.2f), decay = 6f)
            }
            SoundId.WHOOSH -> whoosh()
        }
        if (id != SoundId.AMBIENCE) normalize(out, 0.9f)
        return out
    }

    private fun blank(seconds: Float) = FloatArray((seconds * sampleRate).toInt())

    private fun envelope(i: Int, n: Int): Float {
        val t = i.toFloat() / sampleRate
        val dur = n.toFloat() / sampleRate
        val attack = (t / 0.004f).coerceAtMost(1f)
        val release = ((dur - t) / 0.025f).coerceIn(0f, 1f)
        return minOf(attack, release)
    }

    private fun note(
        out: FloatArray, startSec: Float, durSec: Float, f0: Float, f1: Float = f0,
        amp: Float = 0.6f, harmonics: FloatArray = floatArrayOf(1f), decay: Float = 0f,
        tremHz: Float = 0f, tremDepth: Float = 0f
    ) {
        val s = (startSec * sampleRate).toInt()
        val n = (durSec * sampleRate).toInt()
        var phase = 0.0
        for (i in 0 until n) {
            val idx = s + i
            if (idx >= out.size) break
            val f = f0 + (f1 - f0) * (i.toFloat() / n)
            phase += 2.0 * PI * f / sampleRate
            var v = 0f
            for (h in harmonics.indices) v += harmonics[h] * sin(phase * (h + 1)).toFloat()
            val trem = if (tremHz > 0f) {
                1f - tremDepth + tremDepth * (0.5f + 0.5f * sin(2.0 * PI * tremHz * i / sampleRate).toFloat())
            } else 1f
            out[idx] += v * amp * envelope(i, n) * exp(-decay * i / sampleRate) * trem
        }
    }

    private fun addNoise(
        out: FloatArray, startSec: Float, durSec: Float, amp: Float, lowpassHz: Float,
        decay: Float, rng: Random
    ) {
        val s = (startSec * sampleRate).toInt()
        val n = (durSec * sampleRate).toInt()
        val a = 1f - exp(-2f * PI.toFloat() * lowpassHz / sampleRate)
        var y = 0f
        for (i in 0 until n) {
            val idx = s + i
            if (idx >= out.size) break
            y += a * ((rng.nextFloat() * 2f - 1f) - y)
            out[idx] += y * 3f * amp * envelope(i, n) * exp(-decay * i / sampleRate)
        }
    }

    private fun noiseBurst(seconds: Float, lowpassHz: Float, amp: Float, seed: Int): FloatArray =
        blank(seconds).also { addNoise(it, 0f, seconds, amp, lowpassHz, decay = 0f, rng = Random(seed)) }

    /** 2 s loop; every frequency is a whole number of cycles per 2 s, so the loop point is seamless. */
    private fun ambience(): FloatArray {
        val n = 2 * sampleRate
        val out = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / sampleRate
            val pad = 0.5 * sin(2.0 * PI * 110.0 * t) + 0.35 * sin(2.0 * PI * 165.0 * t)
            val swell = 0.7 + 0.3 * sin(2.0 * PI * 0.5 * t)
            out[i] = (pad * swell * 0.35).toFloat()
        }
        return out
    }

    /** Steady low hum: 90 Hz with odd harmonics and a slow 3 Hz swell. 1 s loop, whole cycles, so it loops seamlessly. */
    private fun wallHum(): FloatArray {
        val out = FloatArray(sampleRate)
        for (i in out.indices) {
            val t = i.toDouble() / sampleRate
            val tone = 0.55 * sin(2.0 * PI * 90.0 * t) + 0.22 * sin(2.0 * PI * 270.0 * t) + 0.1 * sin(2.0 * PI * 450.0 * t)
            out[i] = (tone * (0.85 + 0.15 * sin(2.0 * PI * 3.0 * t))).toFloat()
        }
        return out
    }

    /** Short airy sweep (low-pass opens from 500 to 4500 Hz) used when the snake turns. */
    private fun whoosh(): FloatArray {
        val n = (0.24f * sampleRate).toInt()
        val out = FloatArray(n)
        val rng = Random(99)
        var y = 0f
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val a = 1f - exp(-2f * PI.toFloat() * (500f + 4000f * t) / sampleRate)
            y += a * ((rng.nextFloat() * 2f - 1f) - y)
            out[i] = y * 1.5f * sin(PI * t).toFloat()
        }
        return out
    }

    private fun normalize(buf: FloatArray, peak: Float) {
        var m = 0f
        for (x in buf) m = max(m, abs(x))
        if (m > peak) {
            val g = peak / m
            for (i in buf.indices) buf[i] *= g
        }
    }
}
