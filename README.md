# smART_OS

Native Kotlin/Jetpack Compose Android launcher and personal command environment. This source has been compiled as a debug APK, but it is **not yet a completed or device-verified release**. See `FEATURE_STATUS.md` for implemented features and known gaps. Keep your current home app installed while testing.

## Build

Requirements: JDK 17, Android SDK Platform 35, build tools 35, internet access for first dependency download, and the complete Gradle 8.7 wrapper included here.

```bash
./gradlew --no-daemon testDebugUnitTest assembleDebug assembleDebugAndroidTest
```

The signed debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. The Android test APK is at `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`. Run instrumented tests on an attached Android device or running emulator with `./gradlew connectedDebugAndroidTest`. Debug APKs use a development signing key and are not Play Store releases.

To install on a connected Android device with USB debugging enabled: `adb install -r app/build/outputs/apk/debug/app-debug.apk`. Press Home to select smART_OS. To restore the previous launcher, use Android Settings → Apps → Default apps → Home app, also available from smART_OS settings. Installation and launcher selection have not been verified on a physical device.

The `.github/workflows` directory contains debug-build, emulator, foldable-transition, document-provider and Termux integration workflows. GitHub Actions has built this project and run emulator checks; see `FEATURE_STATUS.md` for the scope and limitations of those checks. Workflow artifacts include a debug APK and test evidence.

## Fedora Linux setup

1. Install JDK 17 and unzip: `sudo dnf install java-17-openjdk-devel unzip`.
2. Install [Android Studio for Linux](https://developer.android.com/studio/install) and use its SDK Manager to install Android SDK Platform 35, Android SDK Build-Tools 35.0.0, and Android SDK Platform-Tools. Accept the displayed SDK licenses.
3. Open this project in Android Studio, or set `ANDROID_HOME` to the SDK location shown in SDK Manager (usually `$HOME/Android/Sdk`) and run the build command above from the project directory. The Gradle wrapper downloads Gradle and dependencies on the first connected build.
4. To run instrumented tests, connect an authorized Android device or start an emulator and run `./gradlew connectedDebugAndroidTest`. The foldable and Termux scripts in `scripts/` are intended for isolated test emulators; the Termux script installs and configures Termux on that emulator.

## Termux

Termux is optional. `termux` attempts to open the installed app. To enable `linux` command requests, install a compatible official Termux version, open it once, enable the option in smART_OS, grant `com.termux.permission.RUN_COMMAND` through Android settings, and set `allow-external-apps=true` in Termux's `~/.termux/termux.properties` according to [Termux's RUN_COMMAND documentation](https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent). Each request is confirmed individually. This permission enables commands with the user's Termux privileges; enable it only for a launcher build you trust.

Commands execute a named executable in Termux's standard `usr/bin`, with literal arguments and a configurable home-relative working directory. Shell operators and variable expansion are not interpreted. Background results are requested via Termux's documented pending-intent mechanism; output can be delayed, truncated, or unavailable. An API 35 emulator test has run an authorized command in an official Termux installation and received its output. This does not verify every device, Termux installation, or command. If service execution fails, open Termux directly.

## Remote workstation shortcuts

The `remote` command and the workstation sidebar open a local list of SSH, RDP, and VNC addresses. Selecting one asks Android to open a compatible installed client. smART_OS does not implement those protocols itself; availability and connection security depend on the chosen client. Do not put credentials in an address: enter them in the remote client. These shortcuts have not yet been tested with every client.

## Privacy and permissions

See `PERMISSIONS.md` for the declared permissions, document access, external app handoffs, and security boundaries.

The launcher needs no account. DataStore and Room store launcher settings, aliases, command history and spaces locally. User-selected documents use the Storage Access Framework; no all-files access is requested. Linux commands are excluded from stored terminal history. Optional AI connections and weather requests use the internet only when the user requests them. AI API keys are stored using Android encrypted shared preferences; API keys are restricted to HTTPS connections, and their encrypted preference file is excluded from backups. HTTP messages without an API key are unencrypted. No analytics or advertising are included.

## Verification

Local debug builds, JVM tests and Android lint have run. GitHub Actions has exercised launcher navigation, terminal output, workspace storage and migration, artwork import, a local AI test endpoint, an official Termux installation, and a simulated foldable transition. Individual runs can fail and should be checked in Actions; a passing subset is not full application verification. The emulator's system storage provider has passed a basic copy/move test; third-party providers and physical phones have not been tested. See `FEATURE_STATUS.md` for outstanding work.
