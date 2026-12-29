#!/usr/bin/env bash
set -u
chmod +x gradlew
adb logcat -c
./gradlew --no-daemon connectedDebugAndroidTest
test_status=$?
mkdir -p screenshots
adb logcat -d -s SMART_TEST:D > screenshots/terminal-diagnostics.txt || true
adb install -r app/build/outputs/apk/debug/app-debug.apk || exit 1
adb shell am force-stop com.smartos.launcher
adb shell am start -n com.smartos.launcher/.MainActivity || exit 1
sleep 5
adb shell screencap -p /sdcard/smart-mobile.png
adb pull /sdcard/smart-mobile.png screenshots/mobile.png || exit 1
adb shell wm size 1800x1600
adb shell wm density 240
adb shell am force-stop com.smartos.launcher
adb shell am start -n com.smartos.launcher/.MainActivity || exit 1
sleep 5
adb shell screencap -p /sdcard/smart-wide.png
adb pull /sdcard/smart-wide.png screenshots/wide.png || exit 1
adb shell wm size reset
adb shell wm density reset
exit "$test_status"
