# Patch notes: real-HRTF integration fixes (v2.2)

Applied on top of the SnakeAudioAdventure Real-HRTF v2.1 project using the vendored OpenAL Soft 1.25.2 build. The patch was compiled and unit-tested successfully in the sandbox; see `TESTING_REPORT.md`.

| Problem found | Fix | Files |
|---|---|---|
| Pitch was dropped on the HRTF path, so food guidance lost its rising/falling pitch | `pitch` is now passed to OpenAL (`AL_PITCH`, clamped 0.5 to 2.0) | `RealHrtf.kt`, `AudioEngine.kt`, `SnakeAudioNative.cpp` |
| OpenAL's own 1/distance attenuation made far food nearly silent and stacked on the game's gain curve | `alDistanceModel(AL_NONE)`; distance level now comes only from `SpatialMath.hrtfSend` (same curve as the Kotlin renderer, never below 0.2) | `SnakeAudioNative.cpp`, `SpatialMath.kt` |
| “Duller when far” was missing on the HRTF path | EFX low-pass direct filter per source (`AL_LOWPASS_GAINHF = 1 - dullness`), only if `ALC_EXT_EFX` is present | `SnakeAudioNative.cpp` |
| Priority ducking and speech ducking were skipped for OpenAL sounds | Same ducking applied once when each sound starts | `AudioEngine.kt` |
| `clearTransient()` could not stop OpenAL sounds | New `nativeStopAll()`; called from `clearTransient()` and on shutdown | `RealHrtf.kt`, `AudioEngine.kt`, `SnakeAudioNative.cpp` |
| No attribution for OpenAL Soft / HRTF | About > “Audio engine” item | `Screens.kt` |
| No distance-send unit coverage | Added `SpatialMath.hrtfSend()` and its test | `SpatialMath.kt`, `SpatialMathTest.kt` |

## Build verification

`gradle test assembleDebug` completed successfully. Debug and Release unit-test suites each passed 96/96 tests, including the new HRTF distance-send test. Native CMake builds completed for `arm64-v8a`, `armeabi-v7a`, `x86`, and `x86_64`.

## Known limitations

The wall hum and ambience remain rendered by the Kotlin mixer (approximate head model), not by OpenAL. Ducking of OpenAL sounds is applied at start rather than continuously. OpenAL runs its own output stream beside the `AudioTrack` mixer, so relative timing and real headphone HRTF perception still require physical-device testing.

## v2.3 landscape-steering patch

The landscape-steering update was applied on top of this v2.2 HRTF implementation and compiled successfully. It adds landscape gameplay
with adaptive board, menu, and direction-pad layouts; absolute screen-direction steering; 32 dp diagonal-tolerant gameplay swipes;
one pending turn with newest-valid-request-wins behavior; stale-request cancellation and illegal-reversal handling; 40% early-step
turn timing; orientation restoration outside gameplay; and activity `configChanges` handling so rotation does not restart the game/audio.

The v2.3 Debug and Release unit-test suites each passed 125/125 tests. See `CHANGES_2.3.md` and `TESTING_REPORT.md` for the full change list
and verification details.
