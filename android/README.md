# Aquaria for Android (ARM64)

This is the initial native Android build scaffold. It uses:

- SDL 2.30.11 for the Android application lifecycle, window and input.
- OpenAL Soft 1.24.3 for audio.
- GL4ES for the legacy desktop OpenGL calls used by BBGE, translated to GLES.
- The existing Aquaria and BBGE C++ sources.

All three dependencies are pinned in the root CMake configuration and fetched
during the native build. The Android app targets `arm64-v8a` (API 23+).

## Build

The GitHub Actions workflow `.github/workflows/android-arm64.yml` prepares the
SDL2 Android Java support sources, builds the APK, and uploads the debug APK.

## Current limitations

This is not yet a playable port. The first goal is to get the native engine
compiled and packaged. Then the remaining work is to verify GL4ES initialization
and rendering on a real GLES device, connect the Android audio backend, adapt
touch controls, and implement import/selection of the user's own Aquaria data.

The source repository does not include commercial game assets. The game data
license explicitly prohibits redistribution; the Android project therefore
does not bundle them.
