# Prompt Video — Android starter project

A native Android app starter built with Kotlin and Jetpack Compose. The first milestone implements the Turkish prompt-entry UI, four visual styles, duration selection, and vertical 9:16 output labeling.

## Current status

- [x] Native Android project structure
- [x] Prompt input
- [x] Sinematik / Anime / 3D / Gerçekçi style selection
- [x] 10 / 15 / 30 / 60 second duration selection
- [x] Video-create button and initial status feedback
- [ ] AI video-generation backend
- [ ] Job status / progress polling
- [ ] MP4 playback and save/share

**Important:** This milestone does not generate a real video yet. The button intentionally explains that the AI video engine is not connected. The next milestone is to choose and integrate a video-generation provider or a self-hosted open-source model. Never put a provider API secret directly in the Android app; route requests through a small backend.

## Build an APK in Android Studio

1. Install Android Studio and the Android SDK Platform 36.
2. Extract this ZIP.
3. In Android Studio choose **Open** and select the `PromptVideoAndroid` folder.
4. Wait for Gradle sync. Use JDK 17 for this Android Gradle Plugin line.
5. Connect your Android phone with USB debugging enabled, or use an emulator.
6. Select **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
7. Android Studio will show the generated APK location, normally `app/build/outputs/apk/debug/app-debug.apk`.

## Technical baseline

- Package: `com.promptvideo.app`
- Min SDK: 26 (Android 8.0)
- Compile / target SDK: 36
- Kotlin + Jetpack Compose + Material 3
