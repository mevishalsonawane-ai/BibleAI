# Divine Harmony roadmap

The development loop (see `DEVELOPMENT_LOG.md`) takes the top unchecked items each cycle.
Move an item to the log when it ships. Add ideas at the bottom of the right section.
Rules: offline-first, no analytics, no new networked feature except through the church server,
every interface string through `t()` with Hindi and Marathi, CI green before a cycle ends.

## Next up (highest value first)
- [x] Swipe left/right between chapters in the reader, with the chapter title animating in (cycle 2)
- [ ] Interface translations: Tamil, Telugu, Malayalam, Gujarati, Kannada (same `t()` tables + coverage test)
- [x] Reading plan reminder: optional daily notification with today's plan reading (cycle 2, inside the daily verse notification)
- [ ] Church notifications: periodic background check (WorkManager, at most every few hours) for new announcements, events and prayer requests
- [ ] Event RSVP ("I'll come") and a shared "people praying" count on prayer requests (server + app)
- [ ] Song sets: save an ordered set of songs for a service and present them back to back
- [ ] Presentation: larger/smaller lyric text, auto-advance timer, and output to a connected TV via Android's Presentation API
- [ ] Sermon notes: a notes page per service with linked verses, saved in My notes
- [ ] Verse memory games: fill in the missing word, and put the words in order
- [x] Search history and recent searches in the reader (cycle 2)
- [ ] Undo for deletes (prayers, notes, memory verses): a snackbar with "Undo" as well as the confirm step
- [ ] Reading plan catch-up: when several days behind, offer to shift the plan so today's reading is next
- [ ] Search: match whole words, and an "exact phrase" option

## Quality
- [ ] Accessibility pass: TalkBack walkthrough of every screen, 200% font scale, touch targets ≥ 48dp
- [ ] Startup performance: Baseline Profile and measuring cold start in CI
- [ ] Emulator UI tests (Compose test rule) for the reader, plans and prayer journal
- [ ] Split `OfflineReader.kt` and `ChurchScreen.kt` into smaller files

## Later / needs a decision
- [ ] More Bibles (needs licence review per edition)
- [ ] Audio Bible (needs a licensed source)
- [ ] Deploy guide for the church server on a low-cost host, with HTTPS
