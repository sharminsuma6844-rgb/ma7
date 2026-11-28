# MusicU 1.0 beta

A local-audio Android music player built with Kotlin, Jetpack Compose Material 3, and AndroidX Media3 ExoPlayer.

## Included features
- Native Android 12+ SplashScreen API launch screen with a white background and centered original MusicU logo (AndroidX compatibility on Android 6.0+)
- Material 3 Compose interface with an Android 16-inspired expressive layout and Android 12+ dynamic color support
- Lightweight native RenderEffect blur accents on the Now Playing artwork panel (Android 12+), with graceful fallback on older Android versions
- Settings screen with theme controls and an About section showing `~✨made by Saad ✨~` and `Version 1.0 beta`
- Six selectable palettes: Blue, Ocean, Sage, Rose, Amber, and Mono
- Import multiple local audio files using Android's document picker
- Persist selected audio-file access and library entries
- Play, pause, previous, next, and seek with Media3 ExoPlayer
- Custom adaptive launcher icon extracted from the original MusicU glyph in the supplied screenshot; the glyph is recolored dark brown on a flat solid peach background, with no waves, patterns, or gradients

## Requirements
- Android Studio Ladybug or newer
- JDK 17
- Android SDK Platform 35
- Gradle 8.9 (the included GitHub Actions workflow installs this version)

## Open and build in Android Studio
1. Extract the ZIP.
2. In Android Studio, choose **Open** and select the `MusicU-2.0` folder containing `settings.gradle.kts`.
3. Allow Gradle sync to finish and download dependencies.
4. Select the `app` run configuration and run on a device or emulator.
5. To create an APK, choose **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
6. The debug APK is created at `app/build/outputs/apk/debug/app-debug.apk`.

## Build on GitHub
Upload the *contents* of this `MusicU-2.0` folder to the root of a GitHub repository (so `.github`, `app`, `build.gradle.kts`, and `settings.gradle.kts` are at repository root). The workflow at `.github/workflows/android.yml` installs JDK 17 and Gradle 8.9, runs `gradle --no-daemon :app:assembleDebug`, and uploads `MusicU-2.0-debug-apk` as a workflow artifact. You can start it with a push to `main` or manually from **Actions > Build MusicU Android APK > Run workflow**.

## Notes
- The app uses Android's document picker and does not request broad storage access. The user selects which audio files MusicU can read.
- Local-file playback is implemented with ExoPlayer. A persistent media notification and dedicated background playback service are not included yet.
- The ZIP structure is a single Android Studio project folder; open the inner `MusicU-2.0` folder after extraction.
- The project has not been compiled or device-tested in this environment. The first Gradle build must be verified in Android Studio or GitHub Actions.

## Launcher icon
The launcher icon uses the original MusicU symbol artwork, centered in dark brown on a peach background.
Legacy density PNGs are explicitly circular with transparent corners. Android 8.0+ uses an adaptive icon;
the device launcher applies its own supported mask (often circular), so the exact adaptive outer shape can
vary by launcher. The foreground logo remains centered and unchanged.


## Native launch screen
The launcher activity uses AndroidX Core SplashScreen. Android 12 and newer display the platform splash screen; Android 6.0–11 use the AndroidX compatibility implementation. The splash background is white and the centered splash glyph is derived from the original MusicU logo.


## UI update
The launcher icon artwork and native splash-screen resources are preserved unchanged in this update. The interface now groups appearance controls and app information under Settings. Blur is limited to decorative ambient accents to keep rendering lightweight.
