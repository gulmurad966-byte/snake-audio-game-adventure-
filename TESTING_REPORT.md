# Testing report — SnakeAudioAdventure v2.3 landscape steering

## Verified build

The v2.3 landscape-steering changes were merged on top of the verified v2.2 Real-HRTF project. The command below completed successfully after a clean build:

```text
/home/ubuntu/gradle-8.7/bin/gradle clean test assembleDebug
```

Result: **BUILD SUCCESSFUL**.

The Debug unit-test suite passed **125/125** tests and the Release unit-test suite passed **125/125** tests. This includes the new absolute steering, latest-valid pending-turn, swipe classification, early-turn timing, and orientation-controller tests. Native CMake builds completed for `arm64-v8a`, `armeabi-v7a`, `x86`, and `x86_64`; both OpenAL Soft and `libsnakeaudio_native.so` are packaged for all four ABIs.

APK signature verification passed with APK Signature Scheme v2 and one signer. The APK SHA-256 is:

```text
3aa4aff27a532bd0594650c7d3b7d7194417407e801a3094079ca5a6e17b43af
```

The build emitted two existing OpenSL backend narrowing warnings and two existing `WarningPlanner` “condition is always true” Kotlin warnings. They did not fail compilation or tests and were not part of the v2.3 steering changes.

## v2.3 changes verified by compilation/tests

Landscape gameplay and menu layout, adaptive direction pad, 32 dp diagonal-tolerant gameplay swipes, absolute screen-direction steering, one pending turn with newest valid request winning, stale-request cancellation, immediate turn timing after 40% of a step, orientation restoration outside gameplay, and `configChanges` activity handling are all included in the rebuilt APK.

The v2.2 Real-HRTF path remains included: OpenAL Soft 1.25.2, embedded HRTF data, pitch forwarding, game-controlled distance gain, optional EFX low-pass filtering, ducking, and active-source cleanup.

## Not verified in this environment

A physical Android device with headphones was not available. Therefore actual HRTF perception, front/back positioning, landscape layout fit across device aspect ratios, sensor rotation behavior, swipe feel, OpenAL/`AudioTrack` balance, wired/USB-C/Bluetooth latency, TTS overlap, TalkBack, headphone unplug, audio focus, persistence, and battery behavior still require device testing.

The wall hum and ambience remain on the Kotlin mixer. OpenAL ducking is applied at sound start rather than continuously, and OpenAL and `AudioTrack` use separate output streams.
