# Snake Audio Adventure (version 2.3, landscape steering + Real-HRTF)

Audio-first, offline, Nokia-style Snake for Android, built for blind and visually impaired players. English only.
Developed by Awais Lovely. Package `com.snakeaudio.adventure` - Kotlin, Jetpack Compose, DataStore, minSdk 26, compile/target SDK 34.
No internet permission, no account, no personal data. All sounds are synthesized in code (no audio asset files).

## STATUS - read first
The v2.3 source was compiled in the Manus sandbox with Android SDK 34, NDK 27.2, CMake 3.22.1 and Gradle 8.7. Debug and Release
unit-test suites passed 125/125 tests each, and native builds completed for four ABIs. See `TESTING_REPORT.md` for the exact verification.
Physical-device headphone testing remains outstanding; do not infer actual HRTF perception from a successful compile.

## Build (Android Studio)
1. Android Studio Koala or newer, Android SDK 34. File > Open > this folder; let Gradle sync (internet needed once).
   If the wrapper is missing: choose "Use Gradle from: Android Studio default" or run `gradle wrapper --gradle-version 8.7`.
2. Debug APK: Build > Build APK(s) -> `app/build/outputs/apk/debug/app-debug.apk` (or `./gradlew assembleDebug`).
3. Unit tests: `./gradlew test`.
4. Release APK needs your own keystore and a `signingConfig` in `app/build.gradle.kts`.

## What changed in version 2
* Speed bug fixed at the root. Version 1 started at 320 ms per step on a 20 x 15 board: from the centre the head is 10 steps
  from a wall, so the first crash came after about 3 seconds. Level 1 is now 1100 ms (about 11 s to the wall), then 950, 850, 750,
  670, 600, 540, 490, 445, 405 ms, then 7% faster per level. Easy x1.3, Advanced x0.8, Game speed setting (Very slow .. Fast),
  hard floor per mode (never uncontrollably fast). Practice is a constant 1600 ms. Early-turn rule: if a swipe arrives after at
  least half a step, the step happens immediately (never skips a cell, at most doubles the pace briefly).
* Start sequence: welcome + "developed by Awais Lovely", main menu, mode intro and short gesture instructions (double-tap skips),
  spoken countdown Three, Two, One, Go, then play. TalkBack advice is spoken if touch exploration is on; the game never changes TalkBack.
* Own gesture system, no TalkBack dependence: one-finger swipe (56 dp minimum, dominant axis 1.4x, one event per touch, no 180-degree reversal),
  double-tap = Safe Direction Guidance, touch-and-hold = Scan, triple-tap = Status, two-finger tap = pause / back.
  Four large direction buttons remain; settings choose swipe, buttons or both (one is always kept on). Keyboard: arrows/WASD, G, C, I, P/Space.
* Fully spoken, gesture-driven menus (swipe up/down browse, right or double-tap select, left = lower value / back, tap repeats).
* Spoken warnings: "Wall is four steps ahead", "Warning. Wall ahead. Turn left or right.", "Body danger two steps ahead",
  "Left turn is unsafe". Speech never overlaps itself (priority + interrupt rules in `Speaker`). Warning window is about 2.5 to 6 seconds of
  reaction time depending on sensitivity, with separate wall and body sensitivity.
* Safe Direction Guidance (`GuidanceAdvisor`), Status, Scan, Practice mode (cannot crash, explains how to continue), calibration with
  front-left/right, rear-left/right, direct left/right, front/rear centre, and a headphone check.
* Audio priority: collision > immediate danger > safe-direction > warnings > food location > food collected > movement > ambience.

## Version 2.1: food guidance and wall/turn cues (from the agreed call requirements)
* Food Guidance Audio (setting "Food guidance audio", on by default, works in every mode, extra loud and with spoken hints in Practice):
  the food chime plays from its true position relative to the snake's heading; closer = louder and higher, farther = quieter and lower,
  with an extra lift or drop after each step that moves toward or away from the food. The snake's own slither sound comes from straight ahead,
  so when the two sounds line up the snake is heading at the food. A short bright "locked on" chime plays once when the food is exactly in line ahead.
* Wall hum: a low steady 90 Hz hum (clearly different from the bright food chime and the pulsed warning buzz) that exists only when a wall is
  within three steps, louder as it gets closer, positioned ahead / left / right (side walls quieter). The earlier warning beeps and spoken
  warnings still start sooner, as before.
* Turning: the listener frame always rotates with the snake (everything is rendered head-relative); each accepted turn plays a short whoosh toward the new side.
* Distance: far sounds are quieter and duller (low-pass), near sounds louder and brighter, in both audio modes.
* Audio Calibration now has a section that plays food chime, locked-on chime, wall hum, snake slither, turn whoosh, wall warning and body warning
  from front, right, back or left (swipe left/right on the item to choose the direction and hear it).

## Real HRTF backend (see PATCH_NOTES.md for the v2.2 fixes)
The Android build now embeds OpenAL Soft 1.25.2 with its default HRTF dataset and builds it through the Android NDK. Binaural one-shot
sounds are sent to the native OpenAL HRTF renderer when `realHrtf` is enabled; the existing Kotlin renderer remains the fallback when
OpenAL, the HRTF extension, or the device audio backend is unavailable. The steady wall hum and ambience continue to use the existing
low-latency mixer so their live loop updates remain lightweight.

This is a real measured HRTF dataset, but it is not personalized to an individual listener. Front/back and elevation perception can still
vary by person. OpenAL Soft is LGPL-licensed; the source is included under `app/src/main/cpp/third_party/openal-soft`, and no runtime download
or internet permission is needed.

## Structure (`app/src/main/java/com/snakeaudio/adventure`)
`game` pure engine (`SnakeGame`, `DangerPredictor`, `GuidanceAdvisor`, `GameConfig`/`SpeedCurve`) - `audio` (`SoundBank`, `AudioEngine`,
`PriorityManager`, `WarningPlanner`, `SpokenWarningPlanner`, route/focus) - `spatial` (`SpatialMath`) - `accessibility` (`Speaker`) -
`controls` (`Gestures`, `DirectionPad`) - `rendering` - `settings`, `storage` - `ui` (`GameViewModel`, `AudioMenu`, screens).
Tests: `app/src/test/java/...`. `tools/fuzz_predictor.py` cross-checks the danger-prediction math.

## Honest limitations
* The real-HRTF path uses the embedded OpenAL Soft 1.25.2 default HRTF dataset for binaural one-shot sounds when enabled. `SpatialMath` remains
  the fallback parametric spherical-head renderer: Woodworth interaural delay, Brown-Duda head-shadow filter per ear, level difference, distance,
  and a rear low-pass/level cue. The dataset is not personalized; front/rear and elevation perception varies by listener, and actual activation
  still needs physical-device headphone testing.
* Audio uses AudioTrack low-latency mode, not Oboe/AAudio. Latency depends on the phone; Bluetooth often adds 100+ ms.
* Swipe velocity thresholds are not used; distance and axis dominance are.
* English literals are in code (not `strings.xml`). Speech uses the device's English voice, falling back to US English.
* Android gesture navigation may still win at screen edges; the game requests exclusion zones but Android limits them.

## Version 2.3: landscape gameplay and direct steering
Gameplay uses landscape orientation with the board on the left and adaptive controls/menu content on the right. Gameplay swipes use a
32 dp threshold and diagonal-tolerant dominant-axis classification. Steering is absolute and has one pending request: the newest valid
request wins, same-as-heading cancels a pending turn, and illegal reversals are rejected without erasing a valid turn. A valid turn can
trigger the next step after 40% of the current step; orientation is restored when leaving gameplay and activity recreation is avoided
with `configChanges`. See `CHANGES_2.3.md` for the complete change list.

The v2.2 patch remains included: OpenAL pitch forwarding, game-controlled distance gain, optional EFX low-pass filtering, OpenAL
priority/speech ducking, active-source cleanup, `stopAll()`, About-screen attribution, and `SpatialMath.hrtfSend()` coverage.
