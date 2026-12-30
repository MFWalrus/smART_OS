#!/usr/bin/env bash
set -euo pipefail
mkdir -p document-evidence
trap 'adb shell uiautomator dump /sdcard/smart-failure.xml >/dev/null 2>&1 || true; adb pull /sdcard/smart-failure.xml document-evidence/failure.xml >/dev/null 2>&1 || true; adb shell screencap -p /sdcard/smart-failure.png >/dev/null 2>&1 || true; adb pull /sdcard/smart-failure.png document-evidence/failure.png >/dev/null 2>&1 || true' ERR
chmod +x gradlew
./gradlew --no-daemon assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell mkdir -p /sdcard/Documents/smartos-test/source /sdcard/Documents/smartos-test/destination
adb shell "printf 'smart-os-file-test' > /sdcard/Documents/smartos-test/source/example.txt"
adb shell "printf 'smart-os-move-test' > /sdcard/Documents/smartos-test/source/move.txt"
mkdir -p document-evidence
adb shell wm size 1800x1600
adb shell wm density 240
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
tap_text document-evidence/home.xml 'FILES' 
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
# Exercise copy and move only in disposable emulator storage.
tap_menu_for() {
  local xml_path=$1 file_label=$2
  local coordinates
  coordinates=$(python3 - "$xml_path" "$file_label" <<'PY'
import re, sys, xml.etree.ElementTree as ET
nodes=list(ET.parse(sys.argv[1]).getroot().iter('node'))
def bounds(n): return list(map(int, re.findall(r'\d+', n.attrib.get('bounds',''))))
file=next((n for n in nodes if sys.argv[2] in n.attrib.get('text','')), None)
if file is None: raise SystemExit('File not found in UI: '+sys.argv[2])
f=bounds(file); y=(f[1]+f[3])//2
menus=[n for n in nodes if n.attrib.get('text') == '⋮']
if not menus: raise SystemExit('File menu not found')
menu=min(menus, key=lambda n: abs((bounds(n)[1]+bounds(n)[3])//2-y))
b=bounds(menu)
print((b[0]+b[2])//2, (b[1]+b[3])//2)
PY
)
  adb shell input tap $coordinates
}
dump_ui() {
  local name=$1
  adb shell uiautomator dump /sdcard/smart-ui.xml >/dev/null
  adb pull /sdcard/smart-ui.xml "document-evidence/$name.xml" >/dev/null
}
tap_text document-evidence/browser.xml '▸ source'
sleep 2
dump_ui source
tap_menu_for document-evidence/source.xml 'example.txt'
sleep 1
dump_ui source-menu
tap_text document-evidence/source-menu.xml 'Copy'
sleep 1
dump_ui copying
tap_text document-evidence/copying.xml '← UP'
sleep 1
dump_ui root-copy
tap_text document-evidence/root-copy.xml '▸ destination'
sleep 1
dump_ui destination-copy
tap_text document-evidence/destination-copy.xml 'PASTE'
sleep 3
[ "$(adb shell cat /sdcard/Documents/smartos-test/source/example.txt | tr -d '\r')" = 'smart-os-file-test' ]
[ "$(adb shell cat /sdcard/Documents/smartos-test/destination/example.txt | tr -d '\r')" = 'smart-os-file-test' ]
printf '%s\n' 'Copy preserved the source and copied the expected bytes.' > document-evidence/results.txt
dump_ui after-copy
tap_text document-evidence/after-copy.xml '← UP'
sleep 1
dump_ui root-move
tap_text document-evidence/root-move.xml '▸ source'
sleep 1
dump_ui source-move
tap_menu_for document-evidence/source-move.xml 'move.txt'
sleep 1
dump_ui move-menu
tap_text document-evidence/move-menu.xml 'Move'
sleep 1
dump_ui moving
tap_text document-evidence/moving.xml '← UP'
sleep 1
dump_ui root-destination
tap_text document-evidence/root-destination.xml '▸ destination'
sleep 1
dump_ui destination-move
tap_text document-evidence/destination-move.xml 'MOVE HERE'
sleep 3
if adb shell test -e /sdcard/Documents/smartos-test/source/move.txt; then
  echo 'Move left the source behind.' >&2
  exit 1
fi
[ "$(adb shell cat /sdcard/Documents/smartos-test/destination/move.txt | tr -d '\r')" = 'smart-os-move-test' ]
printf '%s\n' 'Move transferred the expected bytes and removed the source.' >> document-evidence/results.txt
dump_ui destination-after-move
tap_menu_for document-evidence/destination-after-move.xml 'example.txt'
sleep 1
dump_ui rename-menu
tap_text document-evidence/rename-menu.xml 'Rename'
sleep 1
dump_ui rename-dialog
tap_text document-evidence/rename-dialog.xml 'example.txt'
adb shell input keyevent KEYCODE_MOVE_END
for unused in $(seq 1 20); do adb shell input keyevent KEYCODE_DEL; done
adb shell input text renamed.txt
adb shell input keyevent KEYCODE_BACK
sleep 1
dump_ui rename-ready
tap_text document-evidence/rename-ready.xml 'SAVE'
sleep 3
dump_ui after-rename
adb shell ls -la /sdcard/Documents/smartos-test/destination > document-evidence/destination-after-rename.txt
adb shell screencap -p /sdcard/after-rename.png
adb pull /sdcard/after-rename.png document-evidence/after-rename.png
if adb shell test -e /sdcard/Documents/smartos-test/destination/example.txt; then
  echo 'Rename left the old destination name.' >&2
  exit 1
fi
[ "$(adb shell cat /sdcard/Documents/smartos-test/destination/renamed.txt | tr -d '\r')" = 'smart-os-file-test' ]
printf '%s\n' 'Rename preserved the expected bytes.' >> document-evidence/results.txt
dump_ui before-delete
tap_menu_for document-evidence/before-delete.xml 'move.txt'
sleep 1
dump_ui delete-menu
tap_text document-evidence/delete-menu.xml 'Delete'
sleep 1
dump_ui delete-confirm
tap_text document-evidence/delete-confirm.xml 'DELETE'
sleep 3
if adb shell test -e /sdcard/Documents/smartos-test/destination/move.txt; then
  echo 'Confirmed deletion did not remove the disposable file.' >&2
  exit 1
fi
printf '%s\n' 'Confirmed deletion removed the disposable file.' >> document-evidence/results.txt
