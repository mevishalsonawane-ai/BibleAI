# Divine Harmony for Android

Read installed scripture offline in English, Marathi, Hindi, Tamil, Telugu, Malayalam, Gujarati and Kannada. Choose a book, chapter or verse, search an edition, share passages, change text size and save bookmarks, highlights and notes on the device. English includes World English Bible Protestant and Catholic editions. The seven Indian Revised Version editions contain 66 books each. Open **Bible → Tools → Edition credits** for the publisher's notice.

Compare the same reference across editions. Settings includes an optional local daily verse reminder. Study retrieves matching passages and citations offline. The worship library includes line-aligned original and Roman lyrics. The device-only service editor saves drafts, assignments, scripture and song links, and separately published revisions. See AGENTS.md for the standing APK-only, server-free architecture requirement.

## Build and verify

Use JDK 17, Gradle 8.9, Android SDK 35 and Python 3.9+. Run:

```sh
gradle lintDebug testDebugUnitTest assembleDebug
python3 scripts/test_scripture.py
```

The first build downloads the publisher's VPL archives to `build/scripture-cache/<edition-id>.zip`. To build offline, prepopulate this cache and the Android and Gradle dependencies. Normal use of the installed APK requires no scripture download. On first use of each edition the app expands its database into private device storage.

The manifest in `scripture/editions.json` pins the XML text and original copyright notices by SHA-256. Book names come from the corresponding publisher USFM book headers. The importer validates unique references and chapter coverage, retains source verse bridges, and excludes only manifest-listed references for which the publisher supplies no text. New source versions require explicit review and updated hashes. The VPL format contains verse text, without editorial notes or section headings. Scripture text retains its publisher's license.

CI uploads the debug APK after mandatory checks and before the separate emulator smoke step.

## Development handover

The package test reads the final APK, opens all nine edition databases, and compares every stored reference, verse and publisher notice to the locked inputs. The Android unit suite covers reader navigation, song matching, bilingual lyric slides, plan structure, service activities, study terms and reminder scheduling. Device-level installation, upgrades, notification delivery and accessibility require physical verification.

## Offline companion tools

More → Reading plans tracks completion for three plans. The reader offers verse recall, reading aloud with an installed offline voice, edition-specific notes, parallel reading, and curated related readings for selected references. Church Service supports chapter-local verse ranges and named copies of drafts for reuse. Republishing archives the previous published order. Songs accepts personal entries in eight languages, with optional line-aligned Roman lyrics and on-device Roman suggestions on Android 10 or newer. Present lyrics displays two original lines per slide and keeps matching Roman lines together.

Remaining work includes licensed expansion of the bundled worship catalogue, verification of additional Catholic editions, human pronunciation review and physical device benchmarks before choosing an optional local generative model. Study currently retrieves cited local passages.
