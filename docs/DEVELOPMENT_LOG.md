# Development log

Each cycle: **review → fix → enhance → review the diff → CI green → screenshots**. Newest first.
A cycle records what the review found, what shipped, and anything left for the next cycle.

## Cycle 3 — 17 Dec 2026
Reviewed: cycle 2's changes (chapter swipe, recent searches, plan reminder, prayer and memory fixes) and, new this cycle, **songs and presentation** (`SongLibrary.kt`, `WorshipSong.kt`, `PersonalSongs.kt`, `WorshipDisplay.kt`).

**Review findings (all fixed)**
1. Lyrics: the Original / Roman / Both control showed nothing selected in Hindi and Marathi, because the saved English mode was looked up among the translated labels. It now compares the stored keys (`lyricModes`).
2. One damaged personal song (a hand-edited or partly restored copy, or Roman lyrics that no longer line up) threw while the song library loaded, which stopped the app from opening at all. Damaged entries are now skipped (`parsePersonalSongs`); the other songs load.
3. "Add to service" forgot it had been pressed once you left the song, so a second tap listed the song twice. It now checks the draft service (`songInService`) and does not add duplicates.
4. Presentation: the saved slide number could point past the end of a song that had since been edited (a crash). It is now kept inside the song.
5. Presentation (found in the screenshots, also true before this cycle): on Android 15 the full-screen dialog starts below the status bar but keeps the full screen height, so Close / Previous / Next were off the bottom of the screen. Setting the dialog edge to edge or resizing its window did not help on the emulator; the presentation now measures the visible display frame and sizes itself to it (`visibleHeight`).
6. Presentation: Close and Previous were teal on the indigo stage (poor contrast); they now use the stage's light text colour.
7. Song search compiled three regular expressions per song on every keystroke; they are compiled once, and an empty search skips the work.
Cycle 2 code re-read with no new problems found (swipe state, recent-search persistence, reminder action intent).

**Enhancements**
- *Memory verse games*: alongside Recall, **Fill in** blanks out a few words and offers choices for each, and **Word order** shuffles the verse into tiles to tap back in order. Repeated phrases are interchangeable; wrong answers are counted and announced to TalkBack. Works in every script (punctuation such as the danda is kept outside the word, vowel signs inside).
- *Presentation*: A− / A+ lyric size (remembered), tap the right or left side or swipe to change slides, and presentation clickers / keyboards (Page Down/Up, arrows, space, media next/previous). Slide changes are announced to TalkBack.

**Tests added:** `CycleThreeTest` (`MemoryGamesTest`, `PresentationTest`, `SongReviewTest`). Screenshots: memory Fill in and Word order (English, Marathi), presentation, Marathi lyrics.

**Left / skipped:** Tamil, Telugu, Malayalam, Gujarati and Kannada interface translations were not taken this cycle: about 520 strings each should be written or checked by native speakers rather than machine-produced for a worship app. Church background notifications need WorkManager (a new dependency) and are next in line.

## Cycle 2 — 16 Dec 2026
Reviewed: cycle 1's changes (reader search and read-alongside, store handles, church client, server) and, new this cycle, **plans, memory verses and the prayer journal**.

**Review findings (all fixed)**
1. Search highlights could be placed past the end of the snippet (a crash) where lowercasing changes a word's length. The match is now found case-insensitively in the original text and the highlight is clamped.
2. Memory verses: a due verse from a Bible that is no longer installed blocked the whole review queue and showed "All reviewed for today". Such cards are now skipped; a malformed saved reference no longer crashes the screen.
3. Prayer journal: "I prayed" stayed disabled for 24 hours, so praying at night locked the next morning. It now resets each calendar day.
4. Prayer journal: Delete removed a prayer (and its answer note) with one tap. It now asks to confirm.
5. Reading plans did not refresh after "Restore from a copy" until the app was restarted. Now keyed on the restore.
6. Settings: the reminder switch was a separate small target that TalkBack read without its label. Each reminder row now toggles as a whole (Role.Switch).
7. Search scope chips overflowed off-screen in Hindi/Marathi and at large font sizes; they now scroll.

**Enhancements**
- *Swipe between chapters*: swipe left/right in the reader; the page follows the finger and the chapter title slides in from that side. Previous/Next (and swipes) now cross into the neighbouring book (Genesis 50 → Exodus 1).
- *Recent searches*: the last six searches appear in Search with a Clear button.
- *Reading plan in the daily reminder*: optional "Include my reading plan" adds the next plan day to the daily notification, with a "Read today’s plan" button.

**Tests added:** `CycleTwoTest` (chapter crossing and swipe threshold, recent searches, snippet index, next plan reading and reminder line, calendar-day prayer reset, memory queue with a removed Bible). Screenshots: swipe, recent searches, reminder settings.

## Cycle 1 — 16 Dec 2026
**Review findings (all fixed)**
1. Verse rows set `contentDescription = "Verse n"`, which hid the scripture from TalkBack. Now the text is read and the click label says "Verse options".
2. The reader's Tools sheet parsed each Bible's licence HTML on the UI thread. Now loaded in the background.
3. Every query reopened the SQLite file. Read-only handles are now cached per Bible.
4. Today refetched church posts on every visit. Now at most every 15 minutes.
5. A wrong server address or Wi-Fi login page gave "Something went wrong". Now: "This address is not a Divine Harmony church server."
6. Saved (♥) personal songs were lost after songs moved from titles to ids. `repairFavorites` maps them.
7. Server: anyone with the URL could create groups. Added optional `GROUP_CREATION_CODE`, per-address rate limits on sign-up and joining, and a 64 KB request limit.
8. Removing or replacing the AI model during an answer could close the engine mid-use. Generation now holds a lock.

**Enhancements**
- *Read alongside*: a second Bible under each verse (Marathi + English, Hindi + English…), aligned even where verse numbering is bridged.
- Search: Whole Bible / Old Testament / New Testament, match highlighted in a snippet, search from the keyboard.

**Tests added:** `CycleOneTest` (alignment, snippets, favourites, server-response detection), server rate-limit / size / creation-code tests.
