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
for attempt in 1 2 3 4; do
  adb shell uiautomator dump /sdcard/window.xml >/dev/null && adb pull /sdcard/window.xml "$out/first-launch.xml" >/dev/null
  grep -q 'Divine Harmony' "$out/first-launch.xml" && break
  [ $attempt = 4 ] && { echo 'First launch did not show Divine Harmony'; exit 1; }
  sleep 5
done

day=$(( $(date +%s) / 86400 )); d0=$(date +%F); d1=$(date -d yesterday +%F); d2=$(date -d '2 days ago' +%F)
SAMPLE="<string name=\"note-engwebp-PSA 23:4\">Read at grandmother's bedside. Comfort in the valley.</string>
<set name=\"hlc-engwebp\"><string>PSA 23:5=1</string></set>
<set name=\"read-days\"><string>$d0</string><string>$d1</string><string>$d2</string></set>
<string name=\"active-reading-plan\">year</string>
<set name=\"plan-completed-year\"><string>GEN 1</string><string>GEN 2</string><string>GEN 3</string></set>
<string name=\"memory-v1\">[{&quot;e&quot;:&quot;engwebp&quot;,&quot;r&quot;:&quot;PHP 4:6&quot;,&quot;b&quot;:2,&quot;d&quot;:$day,&quot;n&quot;:1},{&quot;e&quot;:&quot;engwebp&quot;,&quot;r&quot;:&quot;JHN 3:16&quot;,&quot;b&quot;:5,&quot;d&quot;:$((day+9)),&quot;n&quot;:6}]</string>
<string name=\"prayers-v1\">[{&quot;id&quot;:&quot;1&quot;,&quot;title&quot;:&quot;Anita's board exams&quot;,&quot;detail&quot;:&quot;&quot;,&quot;for&quot;:&quot;Anita&quot;,&quot;created&quot;:1765000000000,&quot;answered&quot;:null,&quot;answerNote&quot;:&quot;&quot;,&quot;prayed&quot;:4,&quot;lastPrayed&quot;:1765100000000},{&quot;id&quot;:&quot;2&quot;,&quot;title&quot;:&quot;Healing for Uncle Joseph&quot;,&quot;detail&quot;:&quot;&quot;,&quot;for&quot;:&quot;Joseph&quot;,&quot;created&quot;:1765200000000,&quot;answered&quot;:null,&quot;answerNote&quot;:&quot;&quot;,&quot;prayed&quot;:0,&quot;lastPrayed&quot;:null},{&quot;id&quot;:&quot;3&quot;,&quot;title&quot;:&quot;New job for Ravi&quot;,&quot;detail&quot;:&quot;&quot;,&quot;for&quot;:&quot;Ravi&quot;,&quot;created&quot;:1764000000000,&quot;answered&quot;:1765300000000,&quot;answerNote&quot;:&quot;Offer from Pune&quot;,&quot;prayed&quot;:12,&quot;lastPrayed&quot;:null}]</string>"
prefs() { # $1 language, $2 theme, $3 extra preference XML
  printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>\n<string name="content-language">%s</string>\n<string name="theme">%s</string>\n<string name="position-engwebp">PSA 23:4</string>\n<set name="highlights-engwebp"><string>PSA 23:1</string><string>PSA 23:5</string></set>\n<set name="marks-engwebp"><string>PSA 23:6</string></set>\n%s\n</map>\n' "$1" "$2" "$SAMPLE${3:-}" > /tmp/p.xml
  adb push /tmp/p.xml /data/local/tmp/p.xml >/dev/null
  adb shell chmod 644 /data/local/tmp/p.xml
  adb shell am force-stop $pkg
  adb shell run-as $pkg sh -c "'mkdir -p shared_prefs && cp /data/local/tmp/p.xml shared_prefs/bible_preferences.xml'"
}
shot() { # $1 name, $2 route, $3 optional panel to show
  adb shell am force-stop $pkg
  adb shell am start -W -n $pkg/.MainActivity --es open "$2" --es show "${3:-none}" >/dev/null
  sleep 6
  adb exec-out screencap -p > "$out/$1.png"
}

tap_desc() { # taps the element whose content-desc is $1
  adb shell uiautomator dump /sdcard/w.xml >/dev/null && adb pull /sdcard/w.xml /tmp/w.xml >/dev/null
  local b; b=$(grep -o "content-desc=\"$1\"[^>]*bounds=\"\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]\"" /tmp/w.xml | head -1 | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' || true)
  [ -n "$b" ] || { echo "not found: $1"; return 0; }
  local x1 y1 x2 y2; read -r x1 y1 x2 y2 <<<"$(echo "$b" | tr -d '[]' | tr ',' ' ')"
  adb shell input tap $(( (x1 + x2) / 2 )) $(( (y1 + y2) / 2 ))
}

prefs en LIGHT
for r in today bible songs study church plans settings notes prayer memory; do shot "en-$r" "$r"; done
shot en-verse-card today card
prefs hi LIGHT;  shot hi-today today; shot hi-bible bible
shot hi-verse-card today card
prefs ta DARK;   shot ta-today-dark today; shot ta-bible-dark bible
prefs en DARK '<int name="church-tab" value="1" />'; shot en-songs-dark songs; shot en-church-groups-dark church

adb logcat -d -b crash > "$out/crashes.txt"
if grep -q "Process: $pkg" "$out/crashes.txt"; then
  echo 'Divine Harmony crashed'; cat "$out/crashes.txt"; exit 1
fi
echo "Screens captured: $(ls "$out"/*.png | wc -l)"
