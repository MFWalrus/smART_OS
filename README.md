# smART_OS

Native Kotlin/Jetpack Compose Android launcher and personal command environment. This source has been compiled as a debug APK, but it is **not yet a completed or device-verified release**. See `FEATURE_STATUS.md` for implemented features and known gaps. Keep your current home app installed while testing.

## Build

Requirements: JDK 17, Android SDK Platform 35, build tools 35, internet access for first dependency download, and the complete Gradle 8.7 wrapper included here.

```bash
./gradlew --no-daemon testDebugUnitTest assembleDebug assembleDebugAndroidTest
```

The signed debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. The Android test APK is at `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`. Run instrumented tests on an attached Android device or running emulator with `./gradlew connectedDebugAndroidTest`. Debug APKs use a development signing key and are not Play Store releases.

To install on a connected Android device with USB debugging enabled: `adb install -r app/build/outputs/apk/debug/app-debug.apk`. Press Home to select smART_OS. To restore the previous launcher, use Android Settings → Apps → Default apps → Home app, also available from smART_OS settings. Installation and launcher selection have not been verified on a physical device.

The `.github/workflows` directory has separate debug-build and Android emulator-test workflows. For GitHub Actions, upload the project contents to an authorized repository root, including the hidden `.github` directory and Gradle wrapper. These workflows have not been run in a hosted repository.

## Termux

Termux is optional. `termux` attempts to open the installed app. To enable `linux` command requests, install a compatible official Termux version, open it once, enable the option in smART_OS, grant `com.termux.permission.RUN_COMMAND` through Android settings, and set `allow-external-apps=true` in Termux's `~/.termux/termux.properties` according to [Termux's RUN_COMMAND documentation](https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent). Each request is confirmed individually. This permission enables commands with the user's Termux privileges; enable it only for a launcher build you trust.

Commands execute a named executable in Termux's standard `usr/bin`, with literal arguments and a configurable home-relative working directory. Shell operators and variable expansion are not interpreted. Background results are requested via Termux's documented pending-intent mechanism, but output can be delayed, truncated, or unavailable; no real Termux/device test has been performed. If service execution fails, open Termux directly.

## Privacy and permissions

The launcher needs no account. DataStore and Room store launcher settings, aliases, command history and spaces locally. User-selected documents use the Storage Access Framework; no all-files access is requested. Linux commands are excluded from stored terminal history. Optional AI connections and weather requests use the internet only when the user requests them. AI API keys are stored using Android encrypted shared preferences; API keys are restricted to HTTPS connections, and their encrypted preference file is excluded from backups. HTTP messages without an API key are unencrypted. No analytics or advertising are included.

## Verification

Local Gradle builds have produced a debug APK; terminal unit tests and Android lint have run. Android instrumentation tests have been written and their APK built, but have not been run because local software emulators failed to complete Android boot. No physical phone, foldable, Termux, document provider or AI endpoint has been tested. The exact final build/test result should be read alongside `FEATURE_STATUS.md`.
