# Divine Harmony for Android

A Bible and worship app for Indian churches. It works offline in English, Marathi, Hindi, Tamil,
Telugu, Malayalam, Gujarati and Kannada.

* **Today**: the day's verse in your language (66-verse rotation), shareable as an image card; your reading streak;
  your church's next event or latest news; where you stopped reading; your plan, memory verses and prayer list.
* **Home-screen widget**: today's verse in your language; tap to open the chapter.
* **Bible**: nine complete Bibles: the World English Bible (Protestant and Catholic) and the Indian Revised Version in seven languages.
  Go to any passage by name or by typing a reference like `योहान ३:१६`. Search, highlight in four colours, bookmark,
  write notes, compare Bibles side by side, listen with an offline voice, share a verse as text or as an image card.
* **My notes**: every note, highlight and bookmark across all nine Bibles, searchable, with notes exportable as text.
* **Reading plans**: from a seven-day plan up to the whole Bible in a year, the New Testament in 90 days,
  the Gospels in 40 days, and Psalms or Proverbs in a month.
* **Memory verses**: spaced review (1, 2, 4, 8, 16 days) with first-letter hints in every script.
* **Prayer journal**: requests, who they're for, how often you prayed, and how they were answered.
* **Songs**: line-aligned original and Roman lyrics, full-screen presentation, and your own songs with Roman suggestions.
* **Study**: 35 topics for life's situations (anxiety, exams, marriage, grief…), and a question box that finds the
  passages in any of the eight languages. With an optional on-device
  model it also writes a short answer that cites those passages and flags any citation it didn't retrieve.
* **Church**: plan the order of service (readings, songs, who leads each part) and follow it step by step.
  Optionally join your church's private group for announcements, events (add them to your calendar), shared prayer
  requests (say “I’ll come” or “I’m praying” and see how many others have), and the published service, with an optional notification when something new is posted (checked every few hours).
* **Settings**: language, light or dark appearance, text size, a daily verse reminder, the study model, and
  backup: *Save a copy* and *Restore from a copy*, as well as Android's own backup.

See [AGENTS.md](AGENTS.md) for the architecture rules and [server/README.md](server/README.md) for the church server.

## Design

Hymnal indigo for ink and the daily verse, lamp brass as the single accent that marks *where you are*
(the current verse, the next reading, the current part of a service), peacock teal for actions,
kumkum rose for highlights, on a cool limewash background. Interface text uses Noto Sans. English scripture is set in a
serif, and each Indian script in its own Noto face with extra line height. Tokens live in `HarmonyTheme.kt`.

## Build and verify

JDK 17, Gradle 8.9, Android SDK 35, Python 3.9+.

```sh
gradle :server:test lintDebug testDebugUnitTest assembleDebug
python3 scripts/test_scripture.py
```

The first build downloads the publisher's archives to `build/scripture-cache/` and checks each against the SHA-256
in `scripture/editions.json`. CI caches them. To build offline, prepopulate that cache and Gradle's.
CI also installs the APK on an emulator, screenshots every main screen in light, dark, Hindi and Tamil,
and pushes the images to the `ci-screens` branch.

## On-device study model

The app bundles the LiteRT-LM runtime (0.16.1) but no model. On a 64-bit ARM phone, choose a `.litertlm` file
in Study or Settings (for example Gemma 3 1B IT from huggingface.co/litert-community). Answers are generated
from the retrieved passages only, on the phone. LiteRT-LM 0.17 and later ship Java 25 bytecode, which needs a newer
Android Gradle Plugin than 8.7; upgrade both together.

## Content and licences

Scripture: World English Bible (public domain) and Indian Revised Version, © Bridge Connectivity Solutions,
CC BY-SA 4.0, from eBible.org. Each Bible's notice is in the app under Bible → Reading tools.
Fonts: Noto, SIL Open Font License. Bundled songs are public-domain hymns or original sample refrains.
