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
# The emulator's own launcher sometimes freezes and covers the app with an "isn't responding" dialog.
dismiss_system_dialog() {
  # Prefer "Wait": "Close app" restarts the launcher, which on a slow emulator hangs again straight away.
  local b; b=$( { grep -o 'text="Wait"[^>]*bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' "$1"; grep -o 'text="Close app"[^>]*bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' "$1"; } | head -1 | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' || true)
  [ -n "$b" ] || return 0
  local x1 y1 x2 y2; read -r x1 y1 x2 y2 <<<"$(echo "$b" | tr -d '[]' | tr ',' ' ')"
  echo "Dismissing a system 'not responding' dialog"
  adb shell input tap $(( (x1 + x2) / 2 )) $(( (y1 + y2) / 2 ))
  sleep 2
  adb shell am start -W -n $pkg/.MainActivity >/dev/null
}
# A slow emulator can raise the dialog several times while the launcher catches up, so allow a couple of minutes.
for attempt in $(seq 1 12); do
  adb shell uiautomator dump /sdcard/window.xml >/dev/null && adb pull /sdcard/window.xml "$out/first-launch.xml" >/dev/null
  grep -q 'Divine Harmony' "$out/first-launch.xml" && break
  # The dialog may belong to the launcher while Divine Harmony is already in front underneath it.
  resumed=$(adb shell dumpsys activity activities 2>/dev/null | grep "ResumedActivity" || true)
  if grep -q "isn't responding" "$out/first-launch.xml" && [[ "$resumed" == *"$pkg/"* ]]; then
    dismiss_system_dialog "$out/first-launch.xml"; adb shell uiautomator dump /sdcard/window.xml >/dev/null && adb pull /sdcard/window.xml "$out/first-launch.xml" >/dev/null
    echo "Divine Harmony is in front (behind a launcher dialog)"; break
  fi
  [ "$attempt" = 12 ] && { echo 'First launch did not show Divine Harmony'; exit 1; }
  grep -q "isn't responding" "$out/first-launch.xml" && dismiss_system_dialog "$out/first-launch.xml"
  sleep $(( attempt < 6 ? 5 : 10 ))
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
shot() { # $1 name, $2 route, $3 optional panel to show, $4 optional reference or song id
  adb shell am force-stop $pkg
  adb shell am start -W -n $pkg/.MainActivity --es open "$2" --es show "${3:-none}" ${4:+--es reading "'$4'"} >/dev/null
  sleep 6
  adb shell uiautomator dump /sdcard/s.xml >/dev/null 2>&1 && adb pull /sdcard/s.xml /tmp/s.xml >/dev/null 2>&1 \
    && grep -q "isn't responding" /tmp/s.xml && { dismiss_system_dialog /tmp/s.xml; sleep 3; }
  adb exec-out screencap -p > "$out/$1.png"
}

# Church group: seed a real server (started by CI on the host) and sign the app in as its pastor.
church() {
  curl -sf http://localhost:8080/health >/dev/null || { echo "No church server; skipping church screens"; return 1; }
  api() { curl -sf -X "$1" "http://localhost:8080$2" -H 'Content-Type: application/json' ${TOKEN:+-H "Authorization: Bearer $TOKEN"} ${3:+-d "$3"}; }
  json() { python3 -c "import json,sys; print(json.load(sys.stdin)$1)"; }
  local pastor; pastor=$(api POST /v1/users '{"name":"Pastor Thomas"}')
  TOKEN=$(echo "$pastor" | json '["token"]'); local uid; uid=$(echo "$pastor" | json '["id"]')
  local gid; gid=$(api POST /v1/groups '{"name":"St. Mark’s Church, Pune"}' | json '["id"]')
  local soon=$(( ($(date +%s) + 3*86400) * 1000 ))
  api POST /v1/groups/$gid/posts "{\"kind\":\"prayer\",\"title\":\"Healing for Uncle Joseph\",\"body\":\"Surgery on Thursday\"}" >/dev/null
  api POST /v1/groups/$gid/posts '{"kind":"announcement","title":"Choir practice moves to Saturday","body":"6 pm in the church hall. New members welcome."}' >/dev/null
  api POST /v1/groups/$gid/posts "{\"kind\":\"event\",\"title\":\"Christmas carol service\",\"body\":\"{\\\"when\\\":$soon,\\\"place\\\":\\\"Main church\\\",\\\"details\\\":\\\"Bring a candle\\\"}\"}" >/dev/null
  # A second person waiting for approval, so the admin view shows a request.
  local asha; asha=$(TOKEN= api POST /v1/users '{"name":"Asha Kulkarni"}' | json '["token"]')
  local code; code=$(api POST /v1/groups/$gid/invites | json '["code"]')
  TOKEN=$asha api POST /v1/join "{\"code\":\"$code\"}" >/dev/null
  # Cycle 8: an approved member is coming to the event and praying; the pastor is coming too.
  local ravi; ravi=$(TOKEN= api POST /v1/users '{"name":"Ravi Pawar"}'); local rtoken rid
  rtoken=$(echo "$ravi" | json '["token"]'); rid=$(echo "$ravi" | json '["id"]')
  TOKEN=$rtoken api POST /v1/join "{\"code\":\"$code\"}" >/dev/null
  api POST /v1/groups/$gid/members/$rid/approve >/dev/null
  for p in $(api GET /v1/groups/$gid/posts | python3 -c "import json,sys; print(' '.join(str(p['id']) for p in json.load(sys.stdin) if p['kind'] in ('event','prayer')))"); do
    TOKEN=$rtoken api PUT /v1/groups/$gid/posts/$p/response >/dev/null
  done
  local ev; ev=$(api GET /v1/groups/$gid/posts | python3 -c "import json,sys; print([p['id'] for p in json.load(sys.stdin) if p['kind']=='event'][0])")
  api PUT /v1/groups/$gid/posts/$ev/response >/dev/null
  printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>\n<string name="server">http://10.0.2.2:8080</string>\n<string name="token">%s</string>\n<long name="user" value="%s" />\n<string name="name">Pastor Thomas</string>\n<long name="posts-group" value="%s" />\n<boolean name="notify-posts" value="true" />\n</map>\n' "$TOKEN" "$uid" "$gid" > /tmp/c.xml
  adb push /tmp/c.xml /data/local/tmp/c.xml >/dev/null; adb shell chmod 644 /data/local/tmp/c.xml
  adb shell am force-stop $pkg
  adb shell run-as $pkg sh -c "'mkdir -p shared_prefs && cp /data/local/tmp/c.xml shared_prefs/church_account.xml'"
}

tap_text() { # taps the element whose text is $1
  adb shell uiautomator dump /sdcard/w.xml >/dev/null && adb pull /sdcard/w.xml /tmp/w.xml >/dev/null
  local b; b=$(grep -o "text=\"$1\"[^>]*bounds=\"\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]\"" /tmp/w.xml | head -1 | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' || true)
  [ -n "$b" ] || { echo "not found: $1"; return 0; }
  local x1 y1 x2 y2; read -r x1 y1 x2 y2 <<<"$(echo "$b" | tr -d '[]' | tr ',' ' ')"
  adb shell input tap $(( (x1 + x2) / 2 )) $(( (y1 + y2) / 2 ))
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
# Swipe left on the reader: the next chapter (Psalm 24) slides in.
read -r sw sh <<<"$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1 | tr 'x' ' ')"
shot en-bible-before-swipe bible
adb shell input swipe $((sw * 85 / 100)) $((sh / 2)) $((sw * 15 / 100)) $((sh / 2)) 250; sleep 3
adb exec-out screencap -p > "$out/en-bible-swiped.png"
prefs en LIGHT "<string name=\"recent-searches\">shepherd"$'\n'"love one another"$'\n'"living water</string>
<boolean name=\"reminders\" value=\"true\" /><boolean name=\"reminder-plan\" value=\"true\" />"
shot en-bible-recent-searches bible Search
shot en-settings-reminders settings
# Cycle 5: search options. "Whole words" on, then a search typed in and run from the keyboard.
prefs en LIGHT "<string name=\"recent-searches\">shepherd"$'\n'"love one another</string><boolean name=\"search-whole-words\" value=\"true\" />"
shot en-bible-search-options bible Search
tap_text "Words in the verse"; sleep 2
adb shell input text "love%sone%sanother"; adb shell input keyevent 66; sleep 4
adb exec-out screencap -p > "$out/en-bible-search-whole.png"
# Memory verse games (cycle 3): fill in the missing words, and put the words in order.
shot en-memory-fill memory fill
shot en-memory-order memory order
# Cycle 7: the first-letter game, before and after typing the first letters of four words (Philippians 4:6), keyboard open.
shot en-memory-letters memory letters
# Opened as if "First letters" had been chosen (a tapped chip does not reach the app in CI), so the field has focus.
shot en-memory-letters-focus memory letters-type; sleep 2
adb shell input text "Inba"; sleep 3
adb exec-out screencap -p > "$out/en-memory-letters-typed.png"
# Cycle 9: practising every memory verse (not only the due one), without changing the review schedule.
shot en-memory-practice memory practice
# Cycle 10: a finished round with one verse missed offers a shorter round of only that verse.
shot en-memory-practice-missed memory practice-missed
# Presenting a song: larger text and slide controls; and the lyric mode chosen in Marathi.
shot en-present lyrics present 'Amazing Grace'
# Cycle 9: B (as a clicker's "black screen" button sends) blanks the stage; Page Down then brings the same slide back.
adb shell input keyevent 30; sleep 2; adb exec-out screencap -p > "$out/en-present-blank.png"
adb shell input keyevent 93; sleep 2; adb exec-out screencap -p > "$out/en-present-unblank.png"
# Cycle 6: a service with two songs presented back to back, and a streak that ran until yesterday.
svc='[{&quot;title&quot;:&quot;Opening prayer&quot;},{&quot;title&quot;:&quot;Amazing Grace&quot;,&quot;target&quot;:&quot;Lyrics&quot;,&quot;key&quot;:&quot;Amazing Grace&quot;},{&quot;title&quot;:&quot;तुझी स्तुती&quot;,&quot;target&quot;:&quot;Lyrics&quot;,&quot;key&quot;:&quot;तुझी स्तुती&quot;}]'
prefs en LIGHT "<string name=\"service-draft\">$svc</string><string name=\"service-published\">$svc</string><string name=\"lyrics\">Original</string>"
shot en-church-set church
shot en-present-set church present-set
# Page Down (as a presentation clicker sends): the last slide of the first song, then the second song.
adb shell input keyevent 93; sleep 2; adb exec-out screencap -p > "$out/en-present-set-next.png"
adb shell input keyevent 93; sleep 2; adb exec-out screencap -p > "$out/en-present-set-song2.png"
prefs hi LIGHT '<string name="second-edition">engwebp</string>';  shot hi-today today; shot hi-bible bible
shot hi-verse-card today card
prefs mr LIGHT;  shot mr-today today; shot mr-church church; shot mr-settings settings; shot mr-study study
shot mr-lyrics lyrics none 'तुझी स्तुती'
shot mr-memory-order memory order
shot mr-memory-practice memory practice
shot mr-memory-practice-missed memory practice-missed
shot mr-memory-letters memory letters
# Cycle 11: the accessibility pass at twice the system font size (Marathi labels are the longest), then back to normal.
prefs mr LIGHT "<string name=\"service-draft\">$svc</string>"
adb shell settings put system font_scale 2.0
shot mr-large-notes notes; shot mr-large-church church; shot mr-large-prayer prayer; shot mr-large-today today
adb shell settings put system font_scale 1.0
# Cycle 11: each verse in "Your verses" shows how it went in the last practice round.
prefs en LIGHT '<string name="memory-practice-v1">{&quot;engwebp|PHP 4:6&quot;:false,&quot;engwebp|JHN 3:16&quot;:true}</string>'
shot en-memory-last-practice memory
adb shell input swipe $((sw / 2)) $((sh * 3 / 4)) $((sw / 2)) $((sh / 4)) 300; sleep 2
adb exec-out screencap -p > "$out/en-memory-last-practice.png"
# Cycle 12: a plan started six days ago with one day read offers to catch up; "Your verses" offers the verse missed last time.
prefs en LIGHT "<long name=\"plan-started-year\" value=\"$((day - 6))\" />"
shot en-plans-behind plans
prefs mr LIGHT "<long name=\"plan-started-year\" value=\"$((day - 6))\" />"
shot mr-plans-behind plans
# Cycle 13: Today says the plan is behind; a copy's contents are shown before it is restored.
shot mr-today-behind today
prefs en LIGHT "<long name=\"plan-started-year\" value=\"$((day - 6))\" />"
shot en-today-behind today
shot en-settings-restore settings restore-preview
prefs mr LIGHT
shot mr-settings-restore settings restore-preview
prefs ta DARK;   shot ta-today-dark today; shot ta-bible-dark bible
prefs en DARK '<int name="church-tab" value="1" />'; shot en-songs-dark songs; shot en-church-groups-dark church
if church; then
  prefs en LIGHT '<int name="church-tab" value="1" />'
  shot en-church-live church; sleep 3; adb exec-out screencap -p > "$out/en-church-live.png"
  # Cycle 8: the event sheet with "You and 1 other are coming", and the prayer request's sheet, then "I will pray" pressed.
  shot en-church-event church event; sleep 4; adb exec-out screencap -p > "$out/en-church-event.png"
  shot en-church-prayer church prayer; sleep 4; adb exec-out screencap -p > "$out/en-church-prayer.png"
  tap_text "I will pray"; sleep 4; adb exec-out screencap -p > "$out/en-church-praying.png"
  shot en-today-church today; sleep 3; adb exec-out screencap -p > "$out/en-today-church.png"
  # Cycle 4: the church news switch (on), and a news notification's tap opening "My church" even when the Service plan tab was last used.
  shot en-church-news church; sleep 3
  adb shell input swipe $((sw / 2)) $((sh * 3 / 4)) $((sw / 2)) $((sh / 3)) 300; sleep 2
  adb exec-out screencap -p > "$out/en-church-news.png"
  prefs en LIGHT
  adb shell am start -W -n $pkg/.MainActivity -a org.bibleai.CHURCH_NEWS >/dev/null; sleep 9
  adb exec-out screencap -p > "$out/en-church-from-notification.png"
fi
# Cycle 5: two unread church posts by someone else show a count on the Church tab (no server needed: nothing is fetched on Songs).
now_ms=$(( $(date +%s) * 1000 ))
cache='[{&quot;id&quot;:4,&quot;kind&quot;:&quot;prayer&quot;,&quot;title&quot;:&quot;Exams this week&quot;,&quot;body&quot;:&quot;&quot;,&quot;authorId&quot;:2,&quot;author&quot;:&quot;Asha&quot;,&quot;createdAt&quot;:1765000000000},{&quot;id&quot;:5,&quot;kind&quot;:&quot;announcement&quot;,&quot;title&quot;:&quot;Choir on Saturday&quot;,&quot;body&quot;:&quot;&quot;,&quot;authorId&quot;:2,&quot;author&quot;:&quot;Asha&quot;,&quot;createdAt&quot;:1765000000000}]'
printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>\n<string name="server">http://10.0.2.2:8080</string>\n<string name="token">screenshot</string>\n<long name="user" value="1" />\n<long name="posts-group" value="1" />\n<long name="posts-fetched" value="%s" />\n<long name="seen-post" value="3" />\n<string name="posts-cache">%s</string>\n</map>\n' "$now_ms" "$cache" > /tmp/c.xml
adb push /tmp/c.xml /data/local/tmp/c.xml >/dev/null; adb shell chmod 644 /data/local/tmp/c.xml
prefs en LIGHT
adb shell run-as $pkg sh -c "'mkdir -p shared_prefs && cp /data/local/tmp/c.xml shared_prefs/church_account.xml'"
shot en-church-badge songs

adb logcat -d -b crash > "$out/crashes.txt"
if grep -q "Process: $pkg" "$out/crashes.txt"; then
  echo 'Divine Harmony crashed'; cat "$out/crashes.txt"; exit 1
fi
echo "Screens captured: $(ls "$out"/*.png | wc -l)"
