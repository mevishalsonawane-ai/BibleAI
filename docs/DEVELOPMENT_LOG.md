# Development log

Each cycle: **review → fix → enhance → review the diff → CI green → screenshots**. Newest first.
A cycle records what the review found, what shipped, and anything left for the next cycle.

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
