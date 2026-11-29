package com.snakeaudio.adventure.spatial

import com.snakeaudio.adventure.game.RelativePosition
import com.snakeaudio.adventure.settings.AudioMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** First-order head-shadow filter: y[n] = b0*x[n] + b1*x[n-1] - a1*y[n-1]. DC gain 1, high-frequency gain alpha. */
data class HeadShadow(val b0: Float, val b1: Float, val a1: Float) {
    val highFrequencyGain: Float get() = (b0 - b1) / (1f - a1)
}

/** Per-voice rendering parameters. Delays are interaural time differences in (fractional) samples. */
data class SpatialParams(
    val gainL: Float,
    val gainR: Float,
    val delayL: Float = 0f,
    val delayR: Float = 0f,
    val shadowL: HeadShadow? = null,
    val shadowR: HeadShadow? = null,
    /** 0..1: how far behind the listener; drives a pinna-style high-frequency roll-off. */
    val rearAmount: Float = 0f,
    /** 0..1: distance dullness. Far sounds lose high frequencies, near sounds stay bright. */
    val dullness: Float = 0f
)

/**
 * Software binaural renderer based on a parametric spherical-head model (no measured HRTF data is bundled):
 *  - Interaural time difference: Woodworth formula for a 8.75 cm head radius (max about 0.66 ms).
 *  - Head shadow per ear: Brown and Duda's one-pole/one-zero filter, ears at +-100 degrees, so high frequencies
 *    are boosted on the near ear and rolled off on the far ear.
 *  - Broadband level difference (about 5 dB at 90 degrees), plus distance attenuation.
 *  - Rear cue: sources behind the listener are low-pass filtered and slightly quieter.
 * This gives reliable left/right and usable front/back cues, but it is NOT a measured HRTF: front/back accuracy
 * differs between listeners and there is no elevation. STEREO_PAN is plain equal-power panning.
 */
object SpatialMath {
    const val CENTER_GAIN = 0.7071f
    private const val HEAD_RADIUS_M = 0.0875f
    private const val SPEED_OF_SOUND = 343f
    private const val ALPHA_MIN = 0.1f
    private const val THETA_MIN_DEG = 150f
    private const val EAR_AZIMUTH_DEG = 100f
    private const val DISTANCE_ROLLOFF = 0.12f
    private const val MIN_DISTANCE_GAIN = 0.2f
    private const val FAR_EAR_LEVEL_DROP = 0.55f
    private const val BINAURAL_MASTER = 0.75f

    /** 0 for a sound next to the listener, up to 0.8 for one 13 or more cells away. */
    fun distanceDullness(distance: Float): Float = ((distance - 1f) / 12f).coerceIn(0f, 1f) * 0.8f

    /** Level and brightness for the OpenAL HRTF path. OpenAL's own distance model is switched off, so this is the only distance cue. */
    data class HrtfSend(val gain: Float, val lowpassHf: Float)

    fun hrtfSend(pos: RelativePosition): HrtfSend {
        val dist = hypot(pos.ahead.toFloat(), pos.right.toFloat())
        return HrtfSend(distanceGain(dist), 1f - distanceDullness(dist))
    }

    fun distanceGain(distance: Float): Float =
        (1f / (1f + DISTANCE_ROLLOFF * distance)).coerceAtLeast(MIN_DISTANCE_GAIN)

    fun compute(pos: RelativePosition, mode: AudioMode, spatialEnabled: Boolean, sampleRate: Int): SpatialParams {
        if (!spatialEnabled) return SpatialParams(CENTER_GAIN, CENTER_GAIN)

        val ahead = pos.ahead.toFloat()
        val right = pos.right.toFloat()
        val dist = hypot(ahead, right)
        if (dist == 0f) return SpatialParams(CENTER_GAIN, CENTER_GAIN)

        val theta = atan2(right, ahead)   // 0 = ahead, +90 degrees = right, 180 = behind
        val pan = sin(theta)              // -1 .. +1, same for a front and a mirrored rear source
        val dg = distanceGain(dist)
        val dull = distanceDullness(dist)

        if (mode == AudioMode.STEREO_PAN) {
            val phi = (pan + 1f) * (PI.toFloat() / 4f)
            return SpatialParams(cos(phi) * dg, sin(phi) * dg, dullness = dull)
        }

        // ---- binaural (parametric head model) ----
        val lateral = asin(pan.coerceIn(-1f, 1f))
        val itdSeconds = HEAD_RADIUS_M / SPEED_OF_SOUND * (abs(lateral) + sin(abs(lateral)))
        val itdSamples = itdSeconds * sampleRate
        val delayL = if (pan > 0f) itdSamples else 0f
        val delayR = if (pan < 0f) itdSamples else 0f

        val far = 1f - FAR_EAR_LEVEL_DROP * abs(pan)
        val rear = if (pos.ahead < 0) (-ahead / dist) else 0f
        val g = BINAURAL_MASTER * dg * (1f - 0.3f * rear)
        val gL = (if (pan > 0f) far else 1f) * g
        val gR = (if (pan < 0f) far else 1f) * g

        val thetaDeg = theta * 180f / PI.toFloat()
        val shadowR = headShadow(angleDiffDeg(thetaDeg, EAR_AZIMUTH_DEG), sampleRate)
        val shadowL = headShadow(angleDiffDeg(thetaDeg, -EAR_AZIMUTH_DEG), sampleRate)
        return SpatialParams(gL, gR, delayL, delayR, shadowL, shadowR, rear, dull)
    }

    internal fun angleDiffDeg(a: Float, b: Float): Float {
        var d = abs(a - b) % 360f
        if (d > 180f) d = 360f - d
        return d
    }

    /** alpha(theta) from Brown and Duda: 2 facing the ear, 0.1 at 150 degrees (deep shadow). */
    internal fun headShadow(angleFromEarDeg: Float, sampleRate: Int): HeadShadow {
        val alpha = (1f + ALPHA_MIN / 2f) +
            (1f - ALPHA_MIN / 2f) * cos(angleFromEarDeg / THETA_MIN_DEG * PI.toFloat())
        val tau = HEAD_RADIUS_M / (2f * SPEED_OF_SOUND)
        val k = 2f * sampleRate * tau // bilinear transform constant
        return HeadShadow(
            b0 = (1f + alpha * k) / (1f + k),
            b1 = (1f - alpha * k) / (1f + k),
            a1 = (1f - k) / (1f + k)
        )
    }
}
