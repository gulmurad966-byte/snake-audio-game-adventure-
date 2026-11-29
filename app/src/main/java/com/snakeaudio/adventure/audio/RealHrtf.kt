package com.snakeaudio.adventure.audio

import com.snakeaudio.adventure.game.RelativePosition

/**
 * Optional real HRTF backend. OpenAL Soft is compiled into the APK with its
 * default embedded HRTF dataset. If the native library or HRTF context cannot
 * start on a device, the existing Kotlin parametric renderer remains active.
 */
class RealHrtf {
    @Volatile var active: Boolean = false
        private set

    init {
        try {
            System.loadLibrary("snakeaudio_native")
        } catch (_: UnsatisfiedLinkError) {
            active = false
        }
    }

    fun start(sampleRate: Int): Boolean {
        if (active) return true
        return try {
            active = nativeInit(sampleRate)
            active
        } catch (_: UnsatisfiedLinkError) {
            active = false
            false
        }
    }

    /** [pitch] is a playback-rate multiplier; [lowpassHf] is 1 for bright, lower for duller (distance). */
    fun play(samples: FloatArray, position: RelativePosition, gain: Float, pitch: Float, lowpassHf: Float): Boolean {
        if (!active) return false
        return try {
            nativePlay(samples, position.ahead, position.right, gain, pitch, lowpassHf)
        } catch (_: UnsatisfiedLinkError) {
            active = false
            false
        }
    }

    /** Stops every HRTF sound that is still playing. */
    fun stopAll() {
        if (!active) return
        try { nativeStopAll() } catch (_: UnsatisfiedLinkError) { }
    }

    fun stop() {
        if (!active) return
        try { nativeShutdown() } catch (_: UnsatisfiedLinkError) { }
        active = false
    }

    private external fun nativeInit(sampleRate: Int): Boolean
    private external fun nativeIsActive(): Boolean
    private external fun nativePlay(samples: FloatArray, ahead: Int, right: Int, gain: Float, pitch: Float, lowpassHf: Float): Boolean
    private external fun nativeStopAll()
    private external fun nativeShutdown()
}
