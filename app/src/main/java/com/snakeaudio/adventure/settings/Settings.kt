package com.snakeaudio.adventure.settings

import com.snakeaudio.adventure.game.Difficulty
import com.snakeaudio.adventure.game.GameSpeed

enum class AudioMode { BINAURAL, STEREO_PAN }
enum class Sensitivity { LOW, MEDIUM, HIGH }
enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class BeaconRate(val factor: Double) { SLOW(1.5), NORMAL(1.0), FAST(0.65) }

data class Settings(
    val spatialAudio: Boolean = true,
    val audioMode: AudioMode = AudioMode.BINAURAL,
    /** Use the embedded OpenAL Soft HRTF when the device supports the native backend. */
    val realHrtf: Boolean = true,
    val foodVolume: Float = 0.8f,
    val beaconRate: BeaconRate = BeaconRate.NORMAL,
    /** Food guidance audio: closer food is louder and higher, "locked on" chime, slither from the heading side. */
    val foodGuidance: Boolean = true,
    val moveSoundEnabled: Boolean = true,
    val moveVolume: Float = 0.4f,
    val wallVolume: Float = 0.9f,
    val bodyVolume: Float = 0.9f,
    val backgroundVolume: Float = 0.25f,
    /** Optional spoken guidance (warnings, hints, direction echoes). Critical safety speech and menu speech always stay on. */
    val speechGuidance: Boolean = true,
    val speechVolume: Float = 1f,
    /** Adds "turn left / turn right" advice to warnings and enables the guidance gesture's recommendations. */
    val safeGuidance: Boolean = true,
    val swipeControls: Boolean = true,
    val directionButtons: Boolean = true,
    val difficulty: Difficulty = Difficulty.NORMAL,
    val gameSpeed: GameSpeed = GameSpeed.NORMAL,
    val wallSensitivity: Sensitivity = Sensitivity.MEDIUM,
    val bodySensitivity: Sensitivity = Sensitivity.MEDIUM,
    val theme: ThemeMode = ThemeMode.SYSTEM
) {
    /** At least one control method must always stay enabled. */
    fun withSwipe(on: Boolean) = copy(swipeControls = on, directionButtons = if (!on) true else directionButtons)
    fun withButtons(on: Boolean) = copy(directionButtons = on, swipeControls = if (!on) true else swipeControls)
}
