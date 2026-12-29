#!/usr/bin/env bash
set -euo pipefail
curl -fL --retry 3 'https://github.com/termux/termux-app/releases/download/v0.118.3/termux-app_v0.118.3+github-debug_universal.apk' -o "$RUNNER_TEMP/termux.apk"
adb install -r "$RUNNER_TEMP/termux.apk"
adb shell am start -n com.termux/.app.TermuxActivity
for attempt in $(seq 1 90); do
  if adb shell run-as com.termux test -x /data/data/com.termux/files/usr/bin/bash; then break; fi
  sleep 2
done
if ! adb shell run-as com.termux test -x /data/data/com.termux/files/usr/bin/bash; then
  mkdir -p termux-evidence
  adb logcat -d > termux-evidence/logcat.txt
  adb shell dumpsys activity activities > termux-evidence/activities.txt
  adb shell screencap -p /sdcard/termux-setup.png || true
  adb pull /sdcard/termux-setup.png termux-evidence/setup.png || true
  exit 1
fi
adb shell "run-as com.termux sh -c 'mkdir -p files/home/.termux && echo allow-external-apps=true > files/home/.termux/termux.properties'"
adb shell am force-stop com.termux
adb shell am start -n com.termux/.app.TermuxActivity
chmod +x gradlew
./gradlew --no-daemon assembleDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm grant com.smartos.launcher com.termux.permission.RUN_COMMAND
adb shell am start -n com.smartos.launcher/.MainActivity
adb shell am instrument -w -r -e class com.smartos.launcher.TermuxIntegrationTest com.smartos.launcher.test/androidx.test.runner.AndroidJUnitRunner | tee termux-instrumentation.log
grep -Eq 'OK \(1 test\)' termux-instrumentation.log
