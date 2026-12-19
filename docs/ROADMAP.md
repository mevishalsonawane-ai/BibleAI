# Divine Harmony roadmap

The development loop (see `DEVELOPMENT_LOG.md`) takes the top unchecked items each cycle.
Move an item to the log when it ships. Add ideas at the bottom of the right section.
Rules: offline-first, no analytics, no new networked feature except through the church server,
every interface string through `t()` with Hindi and Marathi, CI green before a cycle ends.

## Next up (highest value first)
- [x] Swipe left/right between chapters in the reader, with the chapter title animating in (cycle 2)
- [ ] Interface translations: Tamil, Telugu, Malayalam, Gujarati, Kannada (same `t()` tables + coverage test). Needs native-speaker review of ~520 strings per language; consider asking churches for volunteers.
- [x] Reading plan reminder: optional daily notification with today's plan reading (cycle 2, inside the daily verse notification)
- [x] Church notifications: periodic background check (every few hours) for new announcements, events and prayer requests (cycle 4, an inexact alarm instead of WorkManager: no new dependency)
- [x] Event RSVP ("I'll come") and a shared "people praying" count on prayer requests (server + app) (cycle 8)
- [x] Song sets: present the songs of a service back to back (cycle 6: the service plan is the set; a separately named set was not needed)
- [x] Presentation: larger/smaller lyric text, tap/swipe and clicker keys (cycle 3)
- [ ] Presentation: auto-advance timer, and output to a connected TV via Android's Presentation API
- [ ] Sermon notes: a notes page per service with linked verses, saved in My notes
- [x] Verse memory games: fill in the missing word, and put the words in order (cycle 3)
- [x] Search history and recent searches in the reader (cycle 2)
- [x] Undo for deletes (prayers, memory verses, personal songs): a snackbar with "Undo" as well as the confirm step (cycle 4)
- [x] Reading plan catch-up: when several days behind, offer to shift the plan so today's reading is next (cycle 12; each plan now keeps a start date, existing progress taken as on schedule)
- [x] Search: match whole words, and an "exact phrase" option (cycle 5; every word in any order is now the default)
- [x] Memory games: a "type the first letter of each word" mode, and count a mistake-free game towards "I knew it" (cycle 7)
- [x] Song sets from the service plan: present every song in today's service back to back in one presentation (cycle 6)
- [ ] Songs: sort and group by first line / language, and a quick A–Z jump for long personal libraries
- [x] Church news: "Mark all read" and a small dot on the Church tab when there are posts you haven't opened (cycle 5: a count on the tab and "New" labels; opening the screen marks all read)
- [x] Undo for notes and highlights cleared in the reader, and keep a deleted song's ♥ when it is brought back (cycle 10)
- [x] Backup: show what a copy holds (notes, plans, songs, date saved) before restoring it (cycle 13)
- [ ] Search: a Hindi/Marathi-aware "similar forms" option (प्रेम also finds प्रेमाने, प्रेमळ) without matching unrelated words
- [ ] Widget: a second, larger widget with today's reading-plan passage and a "Read" button
- [ ] Notifications: one settings page listing every notification (daily verse, reading plan, church news) with its time and a test button
- [ ] Song sets: reorder the songs from the presentation (drag in a list) and remember the slide reached when the presentation is closed by mistake
- [ ] Today: a “streak saved” reminder in the evening when a streak is alive but today's reading is not done (only if reminders are on)
- [x] Presentation: show the song's licence / credit line on its first slide, as many churches must display it (cycle 7)
- [ ] Study: keep the last few questions and answers (on this phone) so a written answer can be read again without waiting for the model
- [x] Memory: a short practice of all learned verses (not only the due ones), for before a Sunday school recital (cycle 9)
- [x] Presentation: a blank (black) slide key, as clickers send, to hide the lyrics between songs (cycle 9: B / full stop and a Blank screen button)
- [ ] Church events: let the organiser (author or admin) see *who* said they'll come, for catering and seating; members still see only the count
- [ ] Today: show “You're coming” and the count on the church event row, and a reminder the evening before an event you said you'd come to
- [ ] Church: pull to refresh, and keep showing the cached posts (marked “offline”) when the server cannot be reached
- [ ] Church server: let a member delete their account (name and token) from the app, for privacy, after leaving every church
- [x] Memory: after a practice round, “Practise the ones I missed” instead of the whole round again (cycle 10)
- [x] Reader: “Copy” in the verse sheet (cycle 11)
- [ ] Reader: selecting several verses (long press, then tap) to share, copy, highlight or add to the service together
- [ ] Reader: a “Go to verse” number pad in the passage picker for one-handed use, and remember the last verse reached per chapter
- [x] Memory: show on each verse in “Your verses” how it went in the last practice round (knew it / missed) (cycle 11)
- [ ] Church server: remove expired invite codes, and let an admin archive posts older than a year so the posts list stays short
- [x] Memory: “Practise the ones I missed last time” straight from “Your verses”, using the saved last-practice results (cycle 12)
- [ ] Reader: a “reading mode” that hides the top bar and tab bar while scrolling, for more text on small phones
- [ ] Settings: an in-app text size for the interface (independent of the phone's font size), for older members who keep the phone's default
- [x] Today: “3 days behind” on the reading plan row, so a reader who never opens Plans is told (cycle 13; the catch-up button stays in Plans)
- [ ] Prayer journal: an “I prayed for all of these” button for the open list, and a weekly count of prayers marked answered
- [ ] Storage: when a saved list cannot be read, say so once (cycle 13 keeps the damaged text aside under `damaged-<key>`; a notice and a way to copy it out are left)
- [ ] Backup: restore only part of a copy (for example only the notes, or only the songs), merging with what is on the phone
- [ ] Settings: “Save a copy” reminder: after a month without a saved copy, a quiet line in Settings with the date of the last one
- [ ] Today: the reading plan row's progress ring read by TalkBack as “Day 4 of 365”

## Quality
- [ ] Accessibility pass: TalkBack walkthrough of every screen on a device (cycle 11 fixed switch labels, row buttons and number widths at 200% font, named the song and service buttons; CI now screenshots four screens at 2× font)
- [ ] Startup performance: Baseline Profile and measuring cold start in CI
- [ ] Emulator UI tests (Compose test rule) for the reader, plans and prayer journal
- [ ] Smoke test: `adb shell input tap` does not reach chips, list rows or the memory field in CI (cycles 7–8), while search fields work; find out why. Screens are opened with launch extras meanwhile
- [ ] Split `OfflineReader.kt` and `ChurchScreen.kt` into smaller files

## Later / needs a decision
- [ ] More Bibles (needs licence review per edition)
- [ ] Audio Bible (needs a licensed source)
- [ ] Deploy guide for the church server on a low-cost host, with HTTPS
