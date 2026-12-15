# Divine Harmony architecture

Divine Harmony is an offline-first Android app. Reading, search, songs, presentation, reading plans,
service planning, reminders and study (including the optional on-device language model) run entirely
on the phone and must keep working with no network.

Church groups are the one networked feature, and they are optional:

* The app talks only to a church's own server (`server/`, Ktor + SQLite). There is no central service.
* Membership is enforced on the server (`server/.../Model.kt`, `Policy`). The app reflects the rules but never decides them.
* Church credentials live in the `church_account` preferences file, which is excluded from backups and exports.
* Do not add chat, location, contact upload or analytics.

Reader data lives in the `bible_preferences` file and is covered by Android backup and by
Settings → Save a copy. Bible databases are rebuilt from the APK and kept in `noBackupFilesDir`.

The study model is never bundled or downloaded by the app; the reader imports a `.litertlm` file.
Answers are generated only from passages retrieved from the installed Bible, and citations that are
not among those passages are flagged.

Every change must pass CI: `gradle :server:test lintDebug testDebugUnitTest assembleDebug`,
`python3 scripts/test_scripture.py`, and the emulator smoke test, which also publishes screenshots of
each screen to the `ci-screens` branch.
