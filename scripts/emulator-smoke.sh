#!/usr/bin/env bash
set -euo pipefail
out=build/emulator-diagnostics
mkdir -p "$out"
trap 'adb logcat -d > "$out/logcat.txt" || true; adb exec-out screencap -p > "$out/screen.png" || true' EXIT
apk=app/build/outputs/apk/debug/app-debug.apk
test -s "$apk"
adb wait-for-device
adb logcat -c
adb install -r "$apk" | tee "$out/install.txt"
grep -q Success "$out/install.txt"
adb shell am start -W -n org.bibleai/.MainActivity | tee "$out/launch.txt"
grep -q 'Status: ok' "$out/launch.txt"
sleep 8
adb shell pidof org.bibleai | tee "$out/pid.txt"
test -s "$out/pid.txt"
adb shell uiautomator dump /sdcard/bibleai-window.xml
adb pull /sdcard/bibleai-window.xml "$out/window.xml"
grep -q 'Divine Harmony' "$out/window.xml"
adb logcat -d -b crash > "$out/crashes.txt"
if grep -q 'Process: org.bibleai' "$out/crashes.txt"; then
  echo 'Divine Harmony crashed'
  exit 1
fi
