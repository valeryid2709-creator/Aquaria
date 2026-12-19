# Aquaria for Android (ARM64)

This is a native Android ARM64 build of the Aquaria and BBGE C++ sources.

- SDL2 handles the Android lifecycle, window, and input.
- OpenAL Soft provides audio.
- GL4ES translates the legacy desktop OpenGL calls to OpenGL ES.
- The APK targets `arm64-v8a` (Android 6.0 / API 23 and newer).

## Build

The GitHub Actions workflow `.github/workflows/android-arm64.yml` builds the APK and uploads it as the `aquaria-android-arm64-debug` artifact.

## First launch and game data

The open-source source repository does not contain Aquaria's commercial artwork, music, voice, or other game data. The launcher therefore asks the user to select the installed Aquaria game folder from their own copy. It looks for a `data` directory and copies the selected game's files into the app's private storage. No commercial assets are included in this repository or APK.

The native engine changes its working directory to SDL's private internal storage before starting the game.

## Current limitations

A successful ARM64 APK build does not by itself prove runtime compatibility on every Android device. Rendering, audio, touch controls, and a complete playthrough still require on-device testing. The current launcher implements the first-run game-data import. Android finger taps are bridged to mouse clicks for menu and GUI interaction; touch-specific gameplay controls remain to be completed.
