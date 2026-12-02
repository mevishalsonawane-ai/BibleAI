# Divine Harmony for Android

Read installed scripture offline in English, Marathi, Hindi, Tamil, Telugu, Malayalam, Gujarati and Kannada. Choose a book, chapter or verse, search an edition, share passages, change text size and save bookmarks, highlights and notes on the device. English includes World English Bible Protestant and Catholic editions. The seven Indian Revised Version editions contain 66 books each. Open **Bible → Tools → Edition credits** for the publisher's notice.

Compare the same reference across editions. Settings includes an optional local daily verse reminder. Study retrieves matching passages and citations offline. The worship library includes line-aligned original and Roman lyrics. The device-only service editor saves drafts, assignments, scripture and song links, and separately published revisions. Group enrollment uses offline signed QR exchanges. The creator reviews each request on their own phone. Applicants scan the decision to update their local status. Group administration is tied to the creator’s installation. See AGENTS.md for the standing APK-only, server-free architecture requirement.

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

The package test reads the final APK, opens all nine edition databases, and compares every stored reference, verse and publisher notice to the locked inputs. The Android unit suite covers local publication visibility, role policy, song matching, study terms, combined verse labels and reminder scheduling. Device-level installation, upgrades, notification delivery and accessibility require separate verification. Additional licensed songs, reviewed transliteration ingestion and benchmarked optional model inference remain open.
