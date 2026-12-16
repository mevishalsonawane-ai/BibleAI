# Development log

Each cycle: **review → fix → enhance → review the diff → CI green → screenshots**. Newest first.
A cycle records what the review found, what shipped, and anything left for the next cycle.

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
