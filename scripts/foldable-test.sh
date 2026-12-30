#!/usr/bin/env bash
set -euo pipefail
chmod +x gradlew
./gradlew --no-daemon assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
mkdir -p foldable-evidence
adb shell am start -n com.smartos.launcher/.MainActivity
fold_result=$(adb emu fold)
printf '%s\n' "$fold_result" | tee foldable-evidence/fold-command.txt
if printf '%s\n' "$fold_result" | grep -q '^KO'; then exit 1; fi
sleep 8
adb shell uiautomator dump /sdcard/folded.xml
adb pull /sdcard/folded.xml foldable-evidence/folded.xml
adb shell screencap -p /sdcard/folded.png
adb pull /sdcard/folded.png foldable-evidence/folded.png
grep -Eq 'F1 HOME|FOLD DETECTED' foldable-evidence/folded.xml
coordinates=$(python3 - <<'PY'
import re, xml.etree.ElementTree as ET
root = ET.parse('foldable-evidence/folded.xml').getroot()
for node in root.iter('node'):
    if node.attrib.get('text') == 'APPS':
        bounds = list(map(int, re.findall(r'\d+', node.attrib['bounds'])))
        print((bounds[0] + bounds[2]) // 2, (bounds[1] + bounds[3]) // 2)
        break
else:
    raise SystemExit('App library dock entry not found')
PY
)
adb shell input tap $coordinates
sleep 3
adb shell uiautomator dump /sdcard/library-folded.xml
adb pull /sdcard/library-folded.xml foldable-evidence/library-folded.xml
grep -q 'Search applications' foldable-evidence/library-folded.xml
unfold_result=$(adb emu unfold)
printf '%s\n' "$unfold_result" | tee foldable-evidence/unfold-command.txt
if printf '%s\n' "$unfold_result" | grep -q '^KO'; then exit 1; fi
sleep 8
adb shell uiautomator dump /sdcard/library-unfolded.xml
adb pull /sdcard/library-unfolded.xml foldable-evidence/library-unfolded.xml
grep -q 'Search applications' foldable-evidence/library-unfolded.xml
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME -n com.smartos.launcher/.MainActivity
sleep 4
adb shell uiautomator dump /sdcard/unfolded.xml
adb pull /sdcard/unfolded.xml foldable-evidence/unfolded.xml
adb shell screencap -p /sdcard/unfolded.png
adb pull /sdcard/unfolded.png foldable-evidence/unfolded.png
grep -q 'QUICK ACCESS' foldable-evidence/unfolded.xml
