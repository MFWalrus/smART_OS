#!/usr/bin/env bash
set -euo pipefail
chmod +x gradlew
./gradlew --no-daemon assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell mkdir -p /sdcard/Documents/smartos-test/source /sdcard/Documents/smartos-test/destination
adb shell "printf 'smart-os-file-test' > /sdcard/Documents/smartos-test/source/example.txt"
mkdir -p document-evidence
adb shell am start -n com.smartos.launcher/.MainActivity
sleep 5
adb shell uiautomator dump /sdcard/home.xml
adb pull /sdcard/home.xml document-evidence/home.xml
tap_text() {
  local xml_path=$1 wanted=$2
  local coordinates
  coordinates=$(python3 - "$xml_path" "$wanted" <<'PY'
import re, sys, xml.etree.ElementTree as ET
for node in ET.parse(sys.argv[1]).getroot().iter('node'):
    if node.attrib.get('text') == sys.argv[2]:
        b = list(map(int, re.findall(r'\d+', node.attrib['bounds'])))
        if b[2] > b[0] and b[3] > b[1]:
            print((b[0]+b[2])//2, (b[1]+b[3])//2)
            break
else:
    raise SystemExit('Visible text not found: ' + sys.argv[2])
PY
)
  adb shell input tap $coordinates
}
tap_text document-evidence/home.xml 'Enter command…'
adb shell input text files
adb shell input keyevent 66
sleep 4
adb shell uiautomator dump /sdcard/files.xml
adb pull /sdcard/files.xml document-evidence/files.xml
tap_text document-evidence/files.xml 'CHOOSE FOLDER'
sleep 3
adb shell uiautomator dump /sdcard/picker.xml
adb pull /sdcard/picker.xml document-evidence/picker.xml
adb shell screencap -p /sdcard/picker.png
adb pull /sdcard/picker.png document-evidence/picker.png
tap_text document-evidence/picker.xml 'Documents'
sleep 2
adb shell uiautomator dump /sdcard/documents.xml
adb pull /sdcard/documents.xml document-evidence/documents.xml
tap_text document-evidence/documents.xml 'smartos-test'
sleep 2
adb shell uiautomator dump /sdcard/test-folder.xml
adb pull /sdcard/test-folder.xml document-evidence/test-folder.xml
tap_text document-evidence/test-folder.xml 'USE THIS FOLDER'
sleep 2
adb shell uiautomator dump /sdcard/permission.xml
adb pull /sdcard/permission.xml document-evidence/permission.xml
if grep -q 'text="ALLOW"' document-evidence/permission.xml; then
  tap_text document-evidence/permission.xml 'ALLOW'
elif grep -q 'text="Allow"' document-evidence/permission.xml; then
  tap_text document-evidence/permission.xml 'Allow'
fi
sleep 4
adb shell uiautomator dump /sdcard/browser.xml
adb pull /sdcard/browser.xml document-evidence/browser.xml
adb shell screencap -p /sdcard/browser.png
adb pull /sdcard/browser.png document-evidence/browser.png
grep -q 'source' document-evidence/browser.xml
grep -q 'destination' document-evidence/browser.xml
