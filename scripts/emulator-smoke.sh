#!/usr/bin/env bash
# Installs the debug APK, checks it launches without crashing, then screenshots each main screen.
set -euo pipefail
out=build/emulator-diagnostics
mkdir -p "$out"
trap 'adb logcat -d > "$out/logcat.txt" || true; adb logcat -d -b crash > "$out/crashes.txt" || true' EXIT
apk=app/build/outputs/apk/debug/app-debug.apk
pkg=org.bibleai
test -s "$apk"
adb wait-for-device
adb logcat -c
adb install -r "$apk" | tee "$out/install.txt"
grep -q Success "$out/install.txt"

# First launch: the language chooser must appear.
adb shell am start -W -n $pkg/.MainActivity | tee "$out/launch.txt"
grep -q 'Status: ok' "$out/launch.txt"
sleep 10
adb shell pidof $pkg > "$out/pid.txt"
test -s "$out/pid.txt"
adb exec-out screencap -p > "$out/00-first-launch.png"
adb shell uiautomator dump /sdcard/window.xml >/dev/null && adb pull /sdcard/window.xml "$out/first-launch.xml" >/dev/null
grep -q 'Divine Harmony' "$out/first-launch.xml"

prefs() { # $1 language, $2 theme, $3 extra preference XML
  printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>\n<string name="content-language">%s</string>\n<string name="theme">%s</string>\n<string name="position-engwebp">PSA 23:4</string>\n<set name="highlights-engwebp"><string>PSA 23:1</string></set>\n<set name="marks-engwebp"><string>PSA 23:6</string></set>\n%s\n</map>\n' "$1" "$2" "${3:-}" > /tmp/p.xml
  adb push /tmp/p.xml /data/local/tmp/p.xml >/dev/null
  adb shell chmod 644 /data/local/tmp/p.xml
  adb shell am force-stop $pkg
  adb shell run-as $pkg sh -c "'mkdir -p shared_prefs && cp /data/local/tmp/p.xml shared_prefs/bible_preferences.xml'"
}
shot() { # $1 name, $2 route
  adb shell am force-stop $pkg
  adb shell am start -W -n $pkg/.MainActivity --es open "$2" >/dev/null
  sleep 6
  adb exec-out screencap -p > "$out/$1.png"
}

prefs en LIGHT
for r in today bible songs study church plans settings; do shot "en-$r" "$r"; done
prefs hi LIGHT;  shot hi-today today; shot hi-bible bible
prefs ta DARK;   shot ta-today-dark today; shot ta-bible-dark bible
prefs en DARK '<int name="church-tab" value="1" />'; shot en-songs-dark songs; shot en-church-groups-dark church

adb logcat -d -b crash > "$out/crashes.txt"
if grep -q "Process: $pkg" "$out/crashes.txt"; then
  echo 'Divine Harmony crashed'; cat "$out/crashes.txt"; exit 1
fi
echo "Screens captured: $(ls "$out"/*.png | wc -l)"
