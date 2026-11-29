# SnakeAudioAdventure v2.3.0 build information

The v2.3 landscape-steering source was built with `/home/ubuntu/gradle-8.7/bin/gradle clean test assembleRelease`. The result was `BUILD SUCCESSFUL`, and the unsigned release artifact was signed separately with the private release keystore. The keystore and its credentials are not part of this repository.

Android SDK/target is 34 with minSdk 26. The build used NDK 27.2.12479018, CMake 3.22.1, and the vendored OpenAL Soft 1.25.2 source with embedded HRTF data. Native builds completed for `arm64-v8a`, `armeabi-v7a`, `x86`, and `x86_64`.

The Debug and Release unit-test suites each passed 125/125 tests. APK Signature Scheme v2 and v3 verification passed with one signer. The GitHub Release APK is versionCode 23, versionName 2.3.0, and its SHA-256 is `daff869c253ecb5ec3bf075b40c67219dc1df65e68197d223f919bf6059c138e`.

Physical-device testing with headphones and real landscape/sensor layouts was not performed in the sandbox.
