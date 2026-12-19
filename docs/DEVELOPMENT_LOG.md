# Development log

Each cycle: **review → fix → enhance → review the diff → CI green → screenshots**. Newest first.
A cycle records what the review found, what shipped, and anything left for the next cycle.

## Cycle 13 — 19 Dec 2026
Reviewed: cycle 12's changes (plan start dates and catch-up with its undo, practising the verses missed last time, the tolerant memory and prayer decoders, `withEdits`) and cycle 11's Copy and last practice results, and, next in the rotation, **backup and storage** (`Backup.kt`, `UserLibrary.kt`, the Settings restore flow, how saved lists are read back).

**Review findings (all fixed)**
1. After **Restore from a copy**, Settings stayed open showing the old daily verse switch, time, “Include my reading plan” and Bible text size, and the daily verse alarm kept its old state and time until the app was next opened from scratch (a copy that turned the verse on sent nothing). Settings now re-reads them after a restore, and restoring sets the alarm to match the copy.
2. A copy holding a setting of the wrong type (hand-edited or damaged: text where the text size or a bookmark list should be) was restored as it was, and the app then closed at every launch, as Android cannot read a setting back as another type. Each known setting now has its type (`expectedBackupType`), and an entry of another type is left out of the restore; everything the app writes still round-trips (tested).
3. A damaged service plan (`service-draft` / `service-published` / a template) closed the Church screen every time it opened (the Service plan tab is its default), and adding a song or a reading to the service closed the app too. Unreadable items are now left out (`decodeItems`), and an unreadable list falls back to the starting service.
4. Before saving over a list that could not be read in full (memory verses, prayers, service plan), the original text is now kept aside under `damaged-<key>`, once, and included in backups, so nothing typed is lost for good (part of the roadmap's storage item).
Cycle 12 re-read: the start date is only written when the plan is first seen; the undo writes the earlier start and the shell re-reads storage; `withEdits` trims and keeps the id and date. No new problems found. The backup format is unchanged (version 1); old copies restore as before.

**Enhancements**
- *See what a copy holds before restoring*: choosing a copy now reads and checks it first (a damaged or wrong file is reported straight away, nothing changed), then the confirmation shows when the copy was saved and what it holds: notes, highlights, bookmarks, reading plans started, memory verses, prayers, your songs and service plan items (only those it has), or that it holds settings only. TalkBack reads each row as one line.
- *Today says the plan is behind*: from two days behind, the reading plan row on Today adds “3 days behind. Open the plan to catch up.”, using the same start date and rule as Plans (`todayPlanBehind`), so a reader who never opens Plans is told.

**Tests added:** `CycleThirteenTest` (`BackupStorageReviewTest`, `RestorePreviewTest`, `TodayBehindTest`, with a small in-memory `SharedPreferences`). Screenshots: Today with the plan behind, English and Marathi (`*-today-behind`); the restore confirmation with a copy's contents, English and Marathi (`*-settings-restore`, `show = restore-preview`).

**Left / skipped:** the app does not yet *say* that a list was damaged and kept aside (roadmap). Personal songs keep their own damaged-entry handling (skipped entries are left in place, as before).

## Cycle 12 — 19 Dec 2026
Reviewed: cycle 11's changes (wrapping segment labels, `trailingBelow`, order numbers, named song and service buttons, Copy, last practice results) and cycle 10's reader undo and practice of missed verses, and, back to the start of the rotation, **plans, memory verses and the prayer journal** (`ReadingPlans.kt`, `Memory.kt`, `Prayer.kt`, and where Today reads them).

**Review findings (all fixed)**
1. Today reads the memory verses and the prayer journal at every launch, and both decoders threw on a list they could not read (a hand-edited or damaged backup restores any text). One bad entry closed the app at launch, every time, until its data was cleared. An unreadable list now reads as empty and an unreadable verse or prayer is left out; a verse's step is kept between 1 and 5 (a larger one also crashed the next review).
2. In a prayer's sheet, **Mark answered** and **Pray again** saved only the answer note: a title, “for whom” or details changed in the same sheet were silently lost. Both now keep everything typed (`withEdits`), and, like Save, need a title.
Cycle 11 re-read: the row button under the text, Copy (clipboard via the system service, Android 13's own confirmation), the practice results map (filtered to the verses still kept). No new problems found. Reading plans: ticking, the 10-day window and “Show all” checked and fine.

**Enhancements**
- *Reading plan catch-up*: each plan now keeps the day it started (`plan-started-<plan>`, written the first time the plan is seen, with progress so far taken as on schedule, so nobody is told they are behind after updating). When two or more days' readings before today are unread, the plan shows “You are 5 days behind this plan.” and **Make day 2 today's reading**, which moves the start so the next unread day is today's; ticked days stay ticked, and the move can be undone.
- *Practise the verses I missed last time* on the memory screen, next to Practise all verses, from the results saved in cycle 11: a round of only those verses (in installed Bibles, still kept).

**Tests added:** `CycleTwelveTest` (`PlanCatchUpTest`, `MissedLastTimeTest`, `PlansMemoryPrayerReviewTest`). Screenshots: a plan six days behind in English and Marathi (`*-plans-behind`); the memory screenshot with last practice results now also shows the new button.

**Left / skipped:** Today does not yet say a plan is behind (added to the roadmap). A damaged list is skipped rather than kept aside (roadmap).

## Cycle 11 — 19 Dec 2026
Reviewed: cycle 10's changes (reader undo, TalkBack verse states, jumping within a chapter, practising the verses missed, a deleted song's ♥) and cycle 9's blank stage and practice round, and, new this cycle, **accessibility** across the app (TalkBack labels, 200% system font, touch targets), with new smoke screenshots at twice the font size in Marathi.

**Review findings (all fixed)**
1. The two- and three-way switches (Notes / Highlights / Bookmarks, Praying / Answered, Service plan / My church, theme) cut their labels off after one line, mid-word, with a large system font or a long Marathi label. They now wrap to two lines, centred.
2. In a list row with a button (prayers with “I prayed”, memory verses with Remove, songs with ♥, plan days with a tick), a large system font left the title one word per line beside the button. From 1.5× font size the button now sits under the text (`trailingBelow`).
3. The order numbers in the service plan and a shared service had a fixed width, so “10” broke onto two lines at a large font; they now grow.
4. Every song's ♥ button was read by TalkBack as just “Save song”, so in a list there was no telling which song; it now names the song (`songSaveLabel`). A service item's ⋮ menu was read with the item's English title inside a Hindi or Marathi sentence; the title is now translated.
Cycle 10 re-read: the undo lambdas (they write preferences and the shell re-reads storage), `passageTarget`, the semantics of verses and highlight colours, practice rounds by key. No new problems found. Touch targets: highlight swatches and icon buttons are at least 48 dp (Material's minimum interactive size). Presentation tap zones have Previous/Next keys and buttons for TalkBack users.

**Enhancements**
- *Copy a verse* in the reader's verse sheet: the verse with its reference and Bible, as “Share as text” sends it (`verseShareText`). Android 13+ confirms the copy itself; older phones show “Verse copied”.
- *Last practice result* on each verse in “Your verses”: “Last practice: knew it” or “Last practice: missed”, kept on this phone (`memory-practice-v1`, included in backups like every reader preference); removed verses are forgotten.

**Tests added:** `CycleElevenTest` (`VerseCopyTest`, `LastPracticeTest`, `AccessibilityReviewTest`). Screenshots: Notes, the service plan, the prayer journal and Today in Marathi at 2× font size (`mr-large-*`), and “Your verses” with last practice results.

**Left / skipped:** selecting several verses at once in the reader (the rest of that roadmap item); a full TalkBack walkthrough on a device (the roadmap's accessibility item stays open, now with large-font screenshots in CI).

## Cycle 10 — 18 Dec 2026
Reviewed: cycle 9's changes (blank stage, practice of all verses, leaving a church, server limits) and cycle 8's responses and First letters field, and, new this cycle, **the reader** (`OfflineReader.kt`: going to a passage, the verse sheet, notes, highlights, Tools, TalkBack).

**Review findings (all fixed)**
1. Going to a verse in the chapter already open (a search result, a bookmark, a note, a recent passage or a related reading in the same chapter) marked the verse but did not scroll to it, so it could stay off screen. Each jump now scrolls to the verse, while tapping a verse still does not move the page.
2. Going to a reference the open Bible cannot read (a chapter that is not a number in a hand-edited or restored copy, or a book this Bible lacks) closed the app. Such references are now ignored and a chapter past the end of a book is kept inside it (`passageTarget`).
3. TalkBack could not tell which verses are highlighted or bookmarked (only a colour and a ◆ sign show it, and the ◆ was read as “black diamond” in every language). Each verse now reads its number and text (and the second Bible's, when reading alongside) with “Highlighted”, “Bookmarked” or “You are here” in the reader's language (`verseState`).
4. TalkBack did not say which highlight colour a verse has (only a border shows it); the chosen colour is now read as selected. The text size slider was read without its name; it is now “Text size”.
Cycle 9 re-read: the practice round, the blank stage's key and touch handling, leaving and the 404 path, the server's proxy-aware limits. No new problems found (a verse removed in the middle of a practice round could make the round skip one; the new rounds are built from the verses' names, see below).

**Enhancements**
- *Undo in the reader*: clearing a highlight and deleting a note (saving it empty) show a snackbar with **Undo**, which puts back the same colour or the note, unless it was highlighted or written again meanwhile.
- *A deleted song's ♥ comes back with Undo* (it was dropped with the song).
- *Practise the verses I missed*: a practice round with mistakes ends with **Practise the 2 verses I missed**, a shorter round of only those verses (the same reference in another Bible counts as a different verse); **Practise all verses** is still there. A round without mistakes offers **Practise again** as before.

**Tests added:** `CycleTenTest` (`ReaderReviewTest`, `ReaderUndoTest`, `PractiseMissedTest`). Screenshots: a finished round with one verse missed, in English and Marathi (`show = practice-missed`).

**CI note:** the first build failed to compile (`selected = chosen` inside `semantics {}` was taken as the reader's selected verse); fixed with `this.selected`. In the green run, the emulator's own *Pixel Launcher isn't responding* dialog appeared over two English reader screenshots after they were taken; the app was not at fault (see cycle 4).

**Left / skipped:** organisers seeing who will come, and Today's “You're coming”, are still next for the church. The reader's verse sheet and notes are not screenshotted, as taps do not reach sheets in CI.

## Cycle 9 — 18 Dec 2026
Reviewed: cycle 8's changes (“I'll come” / “I'm praying”, translated server messages, confirmations, capped answers, First letters focus) and cycle 7's games and study fixes, and, new this cycle, **the church server** (`server/`: `Main.kt`, `Model.kt`, `Store.kt`, rate limits and request limits).

**Review findings (all fixed)**
1. The 64 KB request limit only checked the `Content-Length` header. A body sent in chunks has none, so it was read whole into memory, whatever its size. Such bodies are now refused (411) before they are read (`Policy.refuseBody`); the app always sends the length.
2. Behind a reverse proxy (which `server/README.md` recommends for HTTPS) every request comes from the proxy's address, so the limit of 20 sign-ups a minute applied to the whole church at once: on a Sunday when many members join, most would be refused. With the new `TRUST_PROXY=true` the limit counts each member's address, taken from the last `X-Forwarded-For` entry (the one the proxy adds; a client cannot choose it).
3. Starting a church group had no limit: on a server without a creation code, one signed-in device could create groups without end. It is now limited to 10 an hour per address.
4. A refused request (429) came with no message, so the app said “The church server returned an error (429).” The server now says “Too many requests from this network. Try again later.”, translated in the app.
5. App, found while checking leaving against the server: after **Leave** the church stayed on screen with a “not a member” error, and its cached news stayed behind: Today kept showing its next event, the Church tab kept its count, and background checks kept asking the server. Leaving (or being removed by an admin, which the server reports as 404) now forgets that church's cached news and shows the churches the reader is still in.
Cycle 8 re-read: response counts (only active members counted, deleting a post deletes its responses), the optimistic count and its rollback, the carry-over of phone-only prayer marks, confirmations, `readCapped`. No new problems found. Server store (parameterised SQL, one synchronised connection, hashed tokens) checked and fine.

**Enhancements**
- *Blank stage* in presentations: **Blank screen** on the stage, or B / full stop on a keyboard or clicker (the “black screen” button most clickers send), turns the stage black to hide the lyrics between songs or during prayer. Any slide key, tap or swipe brings the same slide back without moving on, so a leader who forgot the stage was blank does not skip a verse; while blank, the hidden buttons cannot be pressed by mistake.
- *Practise all verses* on the memory screen: one round through every memory verse (not only the due ones), as before a Sunday school recital, with all four ways to practise. It ends with “You knew 4 of 5 verses.” and **Practise again**; practice never changes the review schedule.

**Tests added:** `CycleNineTest` (`BlankStageTest`, `MemoryPracticeTest`, `ChurchLeaveTest`), server `groupCreationIsRateLimitedAndTooManyRequestsExplained`, `bodiesWithoutALengthAreRefused`, `behindAProxyTheClientAddressComesFromTheProxysHeader`. Screenshots: the stage blanked with B and brought back with Page Down, the practice round in English and Marathi.

**Left / skipped:** organisers seeing *who* said they'll come, and Today showing “You're coming”, are next in line for the church. A member deleting their own account on the server (name and token) is added to the roadmap.

## Cycle 8 — 18 Dec 2026
Reviewed: cycle 7's changes (first-letter game, mistake-free games, credit line, study import fixes) and cycle 6's song sets and Today wording, and, new this cycle, **the church client** (`ChurchClient.kt`, `ChurchScreen.kt`, how server answers and errors reach the reader).

**Review findings (all fixed)**
1. The church server's own messages (“This invite code has expired…”, “Only admins can invite people.”) were shown in English with a Hindi or Marathi interface. Every fixed server message now has a translation (`serverMessage`), and a test reads the server's source so a new message cannot be added without one.
2. Members' roles in the People list were the raw server words (“Admin”, “Contributor”) in every language; they now read “Admin” / “Can publish” / “Member” in the reader's language (`roleLabel`).
3. Delete (a post, for everyone in the church), Remove from church and Leave the church each took effect on one tap, with no way back (leaving needs a new invite and approval). Each now asks first, naming what will happen. TalkBack reads each post's Delete button with the post's title.
4. A server answer was read whole into memory; a wrong address serving a large file could close the app. Answers are now read up to 4 MB (`readCapped`).
5. An answer that was JSON but not the church server's (another service at that address) showed a raw parser message after “Something went wrong:”. It now says the address is not a Divine Harmony church server.
Cycle 7 re-read: first-letter matching, `needsAnswer`, the space check and import messages. No new problems found. The smoke test's typing: the field (and, as found this cycle, chips and list rows) do not respond to `adb shell input tap` in CI although `tap_text` finds them; see below.

**Enhancements**
- *“I'll come” and “I'm praying”* (server and app): on a church event, **I'll come** (and **I can't come after all**); on a prayer request, **I will pray** (and **Take my name off**). The church server keeps who responded; members see only the count and whether they are among them (“You and 2 others are coming”, “3 people are praying”), in the list and in the post's sheet. Only approved members can respond, members who leave stop being counted, and deleting a post deletes its responses. The count changes at once and is put back if the server cannot be reached. Prayers marked “I will pray” on this phone before (kept only on the phone) are sent to the server once and then forgotten locally. Older servers keep working: without counts, prayers fall back to the phone's own mark and events show no button. New route `PUT/DELETE /v1/groups/{g}/posts/{p}/response`.
- *First letters opens the keyboard*: choosing the First letters game gives its field focus at once (and again for each next verse), so the reader can start typing without tapping the field.
- Found in the screenshots: with the field focused, typing “Inba” quickly showed only “In”. The field was cleared after every letter, which made the keyboard restart its input and drop the letters that followed. The field now keeps the letters typed, and only the newly added ones are checked (`newlyTyped`); a deletion or a keyboard's correction adds nothing.
- The church screen can be opened on the newest event or prayer request (`show = event / prayer`), used by the smoke test.

**Tests added:** `CycleEightTest` (`ChurchResponseTest`, `ChurchClientReviewTest`, `FirstLetterFieldTest`), server `membersSayTheyWillComeOrArePraying`. Screenshots: the church list with counts, an event sheet, a prayer request sheet (the smoke test also taps “I will pray”, but that tap does not reach the sheet in CI, see below), First letters opened with focus and four letters typed (the typed screenshot left over from cycle 7 now works).

**Left / skipped:** taps injected with `adb shell input tap` reach text fields (search) but not chips, list rows or sheet buttons in the memory and church screens in CI; screens are now opened by launch extras instead. Find out why (accessibility focus? window insets?) before relying on taps in new smoke steps.

## Cycle 7 — 18 Dec 2026
Reviewed: cycle 6's changes (song sets, Today streak wording and memory count, presentation stage) and cycle 5's search and church unread paths, and, new this cycle, **study and the on-device model** (`StudyScreen.kt`, `StudyLogic.kt`, `LocalModel.kt`, model import in Study and Settings).

**Review findings (all fixed)**
1. Importing a model showed raw English messages in every language: “This file is not a LiteRT-LM model.”, or a system message such as “write failed: ENOSPC (No space left on device)”. Each failure now has its own message in Hindi, Marathi or English (`modelImportMessage`), and a wrong file says to choose one ending in .litertlm.
2. A model is often over a gigabyte, and the copy only failed when the phone filled up, near the end and with the phone left full. The size is now checked against the free space first, with 200 MB to spare (`enoughSpaceForModel`).
3. A written answer cut off by turning the phone or leaving the Study screen came back as if complete: the half answer stayed, with no progress and no Stop. An answer is now marked finished only when the model completes it or the reader presses Stop; otherwise it is written again (`needsAnswer`).
4. A failed answer's message was kept when the Bible was changed for the same question; it is now cleared with the Bible.
Cycle 6 re-read: song set slides and next-song logic, the stage keeping the same elements, service songs found by title, streak wording and memory count. No new problems found. Passage retrieval (`study`, parameterised SQL, 12 rows) and citation checking checked and fine.

**Enhancements**
- *First letters* memory game: type the first letter of each word and the verse appears word by word. Case, punctuation, spaces and vowel signs are ignored, and Hindi/Marathi conjuncts count once (प्र is typed as प whether the keyboard sends it as one cluster or letter by letter). **Show the next word** helps when a word will not come (or the keyboard lacks the script) and counts as a mistake. The four practice modes are now chips that scroll, so Hindi and Marathi labels are never cut off.
- *A mistake-free game counts as “I knew it”*: after Fill in, Word order or First letters with no mistakes, the verse is counted as known and **Next verse** moves on; after mistakes the reader still chooses “I knew it” or “Not yet”.
- *Presentation credit line*: each song's writer, source or licence line appears under its first slide (also in song sets), as many churches must display it.

- Found in the screenshots: the smoke test's typing never reached the game (it tapped the field's label, which is not a node of its own, and then pressed Back, which left the memory screen). It now taps the text field itself, but the letters typed by `adb shell input text` still do not reach the field in CI (no focus is shown; no error is logged). The game's logic is covered by `FirstLetterGameTest`; the typed screenshot is left in the smoke test to be fixed next cycle.

**Tests added:** `CycleSevenTest` (`FirstLetterGameTest`, `PresentationCreditTest`, `StudyReviewTest`). Screenshots: First letters before and after typing four letters (English), First letters in Marathi; the existing presentation screenshot now shows the credit line.

**Left / skipped:** make the smoke test's typing reach the first-letter field (`en-memory-letters-typed.png` still shows the empty game). Event RSVP (server and app) is still next in line; it needs a server schema change and was kept for a cycle of its own.

## Cycle 6 — 17 Dec 2026
Reviewed: cycle 5's changes (search options, unread count on the Church tab, notification and widget link fixes) and cycle 4's church news and undo paths, and, new this cycle, **the Today screen** (`TodayScreen.kt`, the streak, memory, plan and church rows).

**Review findings (all fixed)**
1. The streak line said “You read today” when the reader had only read *yesterday* (a streak stays alive until the day ends, but the wording assumed today's reading was done). Today now says “You read yesterday. Read today to start a streak.” or “4 days in a row. Read today to keep it going.” until today's reading is recorded (`streakMessage`).
2. Today counted memory verses from a Bible that is no longer installed, so it said “1 verse to review today” while the memory screen (which skips them since cycle 2) said “All reviewed for today”. Both now count the same verses (`reviewCount`).
3. With a Bible that lacks today's verse (a missing book or different verse numbering), the verse card stayed blank. It now says “Today’s verse could not be opened.”
Cycle 5 re-read: search narrowing and matching, the singleTop link handling and launch key, the church preference listener and unread count, the notification permission check. No new problems found. The Today church row (cached posts, refreshed at most every 15 minutes) and the plan row checked and fine.

**Enhancements**
- *Song sets from the service plan*: the service plan has **Present all N songs**, which presents every song in the service back to back in one presentation (the published order, or the draft before publishing). The stage shows “Song 2 of 3”, the slide number within the song, a **Next song** button to skip the rest of a song, and “Next: …” on a song's last slide so the leader knows what comes. Previous / Next, taps, swipes and clicker keys move across songs. Songs listed by title in older services are found; deleted songs are left out. Single-song presentation is unchanged.

- Found in CI: the first Page Down in a presentation closed the app (a Compose error while the stage removed its hint line and swapped its per-slide scroll state). The same elements changed on every first slide change since cycle 3, but no earlier screenshot had turned a slide. The stage now keeps the same elements from slide to slide (only the texts change, and one scroll state is reset to the top), and the smoke test now pages through a set with clicker keys.
- Found in the screenshots: on the last slide, the disabled Next button disappeared into the indigo stage; it now stays faintly visible.
- Found in the screenshots: “Present all N songs” and “Follow the service” were stacked as two loose rows; they now sit side by side and wrap when the labels are long.

**Tests added:** `CycleSixTest` (`SongSetTest`, `TodayReviewTest`). Screenshots: the service plan with the new button, a two-song set (first slide, then Page Down as a clicker sends it: the last slide with “Next:”, the second song).

**Left / skipped:** a separate, named song set saved apart from the service was not built: the service plan already orders songs, and a second list would duplicate it (roadmap note). Event RSVP is next in line.

## Cycle 5 — 17 Dec 2026
Reviewed: cycle 4's changes (church news notifications, undo for deletes, backup fixes) and cycle 3's follow-ups, and, new this cycle, **widget and notifications** (`VerseWidget.kt`, `DailyReading.kt`, `ChurchNews.kt`, how notification and widget taps reach `MainActivity`).

**Review findings (all fixed)**
1. Tapping the daily verse notification or the widget while the app was already open did not go to the verse. `onNewIntent` was never called (standard launch mode), and where it was, `recreate()` restored the saved screen over the link. The activity is now single top, and a link starts the screens afresh under a new launch key (kept across rotation) instead of recreating; the Bible store is shared so no second set of database handles is opened.
2. The daily verse reminder stopped for good after Android force-stopped the app (alarms are cleared and nothing set it again until the switch was toggled). It is now set again whenever the app opens; setting it again only replaces the same alarm.
3. Church news: each check replaced the notification with only the newest posts, so posts announced earlier but not yet opened disappeared from it. A notification now lists every unread post, and is only raised when something arrived since the last one (`postsToAnnounce`; posts stay unread until the church screen is opened, kept apart from “last announced”).
4. Church news: with notifications blocked, the background check still used the network and quietly marked the posts as seen. It now checks permission and Android's per-app block first and does nothing.
5. Church news: the notification stayed in the shade after the posts were read in the app; it is now cleared when the church screen loads them.
Widget refresh (every 3 hours and on a language change, off the main thread) and the reminder receiver's work off the main thread checked and fine. Cycle 4's undo paths (prayers, memory verses, songs) and backup size limit re-read with no new problems.

**Enhancements**
- *Search options*: a verse now matches when it contains every word you typed, in any order (one word works as before). **Exact phrase** asks for the words together and in order; **Whole words** stops “love” matching “beloved”. Both are remembered. Matching ignores case and works in Hindi and Marathi: vowel signs and joiners count as part of the word, so “देव” does not match “देवाने”. Every matched word is highlighted in the result.
- *Unread church posts*: the Church tab shows a count of posts by others you have not opened yet (TalkBack reads “2 new posts from your church”), kept current as background checks and Today's refresh bring news. Unread posts are marked “New ·” on the church screen while it is open. Opening the church screen marks them read, so a separate “Mark all read” was not needed.

- Found in the screenshots: after searching from the keyboard, the keyboard stayed open over most of the results. Searching now closes it.

**Tests added:** `CycleFiveTest` (`SearchOptionsTest`, `ChurchUnreadTest`). Screenshots: search with Whole words, a whole-word search typed and run from the keyboard, the Church tab count.

**CI note:** one push run hung for 20 minutes *after* the smoke test had passed (39 screens, no crash), while the emulator action shut the emulator down. The run was cancelled and re-run, and passed. If this happens again, add a `timeout-minutes` to the emulator step.

**Left / skipped:** Song sets and event RSVP are next in line. Tamil, Telugu, Malayalam, Gujarati and Kannada interface translations still wait for native-speaker review.

## Cycle 4 — 17 Dec 2026
Reviewed: cycle 3's changes (memory games, presentation controls and sizing, song fixes) and, new this cycle, **backup and storage** (`Backup.kt`, `UserLibrary.kt`, `ScriptureStore.kt`, the Settings backup flow, Android backup rules). Also looked into why the pull-request CI run failed on the last two commits while the push runs passed.

**Review findings (all fixed)**
1. Backup and restore errors were shown in English even with a Hindi or Marathi interface, and a damaged or hand-edited copy showed a raw parser message (for example “No value for t”). Every backup message now goes through `t()`, damaged entries give “This backup is damaged and could not be restored.”, and system errors fall back to the general message (`backupFailure`).
2. Restoring read the chosen file whole: picking a large video by mistake could run the phone out of memory and close the app. Copies are now read up to 16 MB (`readBackupText`) and anything larger is refused as “not a Divine Harmony backup”.
3. Saving a copy to some cloud drives failed, because they do not offer the “wt” (write and truncate) mode. It now falls back to “w”.
4. Memory verses: “Remove” deleted a verse and its review history with a single tap and no way back (now undoable, below).
5. CI: the emulator's own launcher sometimes raises an “isn't responding” dialog over and over on first launch; the smoke test gave up after six tries (30 s), which failed the pull-request runs of the last two commits. The screenshot showed *Pixel Launcher* hanging, with Divine Harmony already open underneath. Pressing “Close app” restarted the launcher, which hung again. The test now presses “Wait”, accepts the launch when Divine Harmony is the activity in front, waits up to about two minutes, and clears such a dialog before each screenshot. The app itself was not at fault.
Cycle 3 code re-read (memory games, presentation key/tap/swipe handling, visible-height sizing, song parsing) with no new problems found. Bible storage (database install, pruning, cached handles) and the Android backup rules (only `bible_preferences`, never church credentials) checked and fine.

**Enhancements**
- *Church news notifications*: on the church screen, “Tell me about new posts” (off by default, asks for notification permission on Android 13+). Every few hours, batched by Android and never waking the phone by itself, the app asks the church's own server for posts; new announcements, events, prayer requests and service orders by other members appear as one notification (one post in full, several as a list). Tapping it opens *My church*. Posts already seen on the church screen are not announced; the first check only notes where you are. The setting and the last seen post live in the church account file, which is never backed up. Implemented with an inexact repeating alarm rather than WorkManager, so no new library; re-armed after a restart, an update, or opening the app after a force stop, and cancelled on sign-out.
- *Undo for deletes*: deleting a prayer, removing a memory verse or deleting one of your own songs shows a snackbar with **Undo** (the confirm step for prayers and songs stays). Undo puts the item back in its place, keeps anything else changed meanwhile, and re-reads storage everywhere.

**Tests added:** `CycleFourTest` (`UndoTest`, `ChurchNotificationTest`, `BackupReviewTest`). Screenshots: church news switch, opening from a church notification.

**Left / skipped:** reading plan catch-up needs a start date per plan, which plans do not record yet (roadmap updated). A deleted song's ♥ is not brought back by Undo (roadmap). Tamil, Telugu, Malayalam, Gujarati and Kannada interface translations still wait for native-speaker review.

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
