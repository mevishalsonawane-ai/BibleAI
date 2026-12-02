# Bible AI for Android

Read installed scripture offline in English, Marathi, Hindi, Tamil, Telugu, Malayalam, Gujarati and Kannada. Choose a book, chapter or verse, search an edition, share passages, change text size and save bookmarks on the device. English includes World English Bible Protestant and Catholic editions. The seven Indian Revised Version editions contain 66 books each. Open **Bible → Tools → Edition credits** for the publisher's notice.

The Android app also includes sample worship songs and a device-only church-service and role preview. Private group accounts, synchronization and model-based answers are under development.

## Build and verify

Use JDK 17, Gradle 8.9, Android SDK 35 and Python 3.9+. Run:

```sh
gradle lintDebug testDebugUnitTest assembleDebug
python3 scripts/test_scripture.py
```

The first build downloads the publisher's VPL archives to `build/scripture-cache/<edition-id>.zip`. To build offline, prepopulate this cache and the Android and Gradle dependencies. Normal use of the installed APK requires no scripture download. On first use of each edition the app expands its database into private device storage.

The manifest in `scripture/editions.json` pins the XML text and original copyright notices by SHA-256. Book names come from the corresponding publisher USFM book headers. The importer validates unique references and chapter coverage, retains source verse bridges, and excludes only manifest-listed references for which the publisher supplies no text. New source versions require explicit review and updated hashes. The VPL format contains verse text, without editorial notes or section headings. Scripture text retains its publisher's license.

CI uploads the debug APK after mandatory checks and before the separate emulator smoke step.
