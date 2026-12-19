package org.bibleai

import android.content.SharedPreferences
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** A plain in-memory SharedPreferences, enough for the storage helpers (they only read, put and apply). */
class MemoryPrefs(initial: Map<String, Any?> = emptyMap()) : SharedPreferences {
    val values = initial.toMutableMap()
    override fun getAll(): MutableMap<String, *> = values.toMutableMap()
    override fun getString(key: String, defValue: String?) = if (key in values) values[key] as String? else defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defValues: MutableSet<String>?) = if (key in values) values[key] as MutableSet<String>? else defValues
    override fun getInt(key: String, defValue: Int) = if (key in values) values[key] as Int else defValue
    override fun getLong(key: String, defValue: Long) = if (key in values) values[key] as Long else defValue
    override fun getFloat(key: String, defValue: Float) = if (key in values) values[key] as Float else defValue
    override fun getBoolean(key: String, defValue: Boolean) = if (key in values) values[key] as Boolean else defValue
    override fun contains(key: String) = key in values
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        val changes = mutableMapOf<String, Any?>(); var clear = false
        override fun putString(key: String, value: String?): SharedPreferences.Editor = apply { changes[key] = value }
        override fun putStringSet(key: String, values: MutableSet<String>?): SharedPreferences.Editor = apply { changes[key] = values }
        override fun putInt(key: String, value: Int): SharedPreferences.Editor = apply { changes[key] = value }
        override fun putLong(key: String, value: Long): SharedPreferences.Editor = apply { changes[key] = value }
        override fun putFloat(key: String, value: Float): SharedPreferences.Editor = apply { changes[key] = value }
        override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = apply { changes[key] = value }
        override fun remove(key: String): SharedPreferences.Editor = apply { changes[key] = null }
        override fun clear(): SharedPreferences.Editor = apply { clear = true }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() {
            if (clear) values.clear()
            changes.forEach { (k, v) -> if (v == null) values.remove(k) else values[k] = v }
        }
    }
}

class BackupStorageReviewTest {
    private fun copyWith(prefs: String) =
        """{"format":"divine-harmony-backup","version":1,"exportedAt":1766100000000,"app":"1.0","prefs":{$prefs}}"""

    @Test fun aSettingOfTheWrongTypeIsLeftOutOfARestore() {
        val values = decodeBackup(copyWith(
            """"reader-size":{"t":"s","v":"big"},"reminders":{"t":"i","v":1},"marks-engwebp":{"t":"s","v":"PSA 23:1"},""" +
            """"plan-started-year":{"t":"i","v":3},"theme":{"t":"s","v":"DARK"},"reminder-time":{"t":"i","v":420},"something-new":{"t":"b","v":true}"""))
        assertEquals(mapOf("theme" to "DARK", "reminder-time" to 420, "something-new" to true), values)
    }

    @Test fun everyKeyTheAppWritesRoundTripsThroughACopy() {
        // A copy made by this app must restore whole: each value has the type the app reads it as.
        val phone = mapOf("reader-size" to 22, "reminders" to true, "reminder-time" to 480, "plan-started-year" to 20_000L,
            "marks-engwebp" to setOf("PSA 23:1"), "highlights-engwebp" to setOf("PSA 23:1"), "hlc-engwebp" to setOf("PSA 23:1=2"),
            "plan-completed-year" to setOf("GEN 1"), "read-days" to setOf("20000"), "favorite-songs" to setOf("Amazing Grace"),
            MEMORY to "[]", PRAYERS to "[]", PERSONAL_SONGS to "{}", "service-draft" to "[]", "note-engwebp-PSA 23:1" to "Comfort",
            "theme" to "DARK", "dark" to false, PRESENT_SIZE to 34, SEARCH_PHRASE to false, "service-templates" to setOf("Sunday"),
            damagedKey(MEMORY) to "[oops")
        assertEquals(phone, decodeBackup(encodeBackup(phone, 1L, "1.0")))
    }

    @Test fun theSavedDateIsRead() {
        assertEquals(1766100000000L, readBackup(copyWith("")).exportedAt)
        assertNull(readBackup("""{"format":"divine-harmony-backup","version":1,"prefs":{}}""").exportedAt)
    }

    @Test fun aDamagedServicePlanDoesNotCloseTheChurchScreen() {
        assertEquals(emptyList<ServiceItem>() to true, decodeItems("not json"))
        assertEquals(emptyList<ServiceItem>() to false, decodeItems(null))
        val good = ServiceItem("Opening prayer")
        val (items, damaged) = decodeItems("[{\"title\":\"Opening prayer\"},{\"person\":\"Ravi\"},7]")
        assertEquals(listOf(good), items); assertTrue(damaged)
        assertEquals(listOf(good) to false, decodeItems(encode(listOf(good))))
    }

    @Test fun aDamagedListIsKeptAsideBeforeItIsSavedOver() {
        val prefs = MemoryPrefs(mapOf("service-draft" to "[{\"title\":\"Welcome\"},{}]"))
        assertEquals(listOf(ServiceItem("Welcome")), loadItems(prefs, "service-draft"))
        assertEquals("[{\"title\":\"Welcome\"},{}]", prefs.values[damagedKey("service-draft")])
        // A wholly unreadable list falls back to the starting service rather than an empty one.
        val broken = MemoryPrefs(mapOf("service-draft" to "{{"))
        assertNull(loadItems(broken, "service-draft"))
        assertEquals("{{", broken.values["damaged-service-draft"])
    }

    @Test fun theFirstDamagedCopyIsNotReplaced() {
        val prefs = MemoryPrefs(mapOf(PRAYERS to "[1]", damagedKey(PRAYERS) to "first"))
        assertEquals(emptyList<Prayer>(), readKeepingDamaged(prefs, PRAYERS, ::decodePrayers))
        assertEquals("first", prefs.values[damagedKey(PRAYERS)])
    }

    @Test fun aReadableListIsNotKeptAside() {
        val card = MemoryCard("engwebp", "JHN 3:16", 2, 20_000, 1)
        val prefs = MemoryPrefs(mapOf(MEMORY to encodeCards(listOf(card))))
        assertEquals(listOf(card), readKeepingDamaged(prefs, MEMORY, ::decodeCards))
        assertFalse(prefs.contains(damagedKey(MEMORY)))
        assertFalse(listDamaged(null, 0)); assertFalse(listDamaged("[]", 0)); assertTrue(listDamaged("[1,2]", 1)); assertTrue(listDamaged("x", 0))
    }
}

class RestorePreviewTest {
    @After fun english() { Ui.language = "en" }

    private val copy = mapOf(
        "note-engwebp-PSA 23:1" to "Comfort", "note-hinirv-JHN 3:16" to "प्रेम",
        "highlights-engwebp" to setOf("PSA 23:1", "PSA 23:5"), "marks-engwebp" to setOf("PSA 23:6"),
        "plan-completed-year" to setOf("GEN 1"), "plan-completed-peace" to emptySet<String>(),
        MEMORY to encodeCards(listOf(MemoryCard("engwebp", "JHN 3:16", due = 0))),
        PRAYERS to encodePrayers(listOf(Prayer("1", "Exams", "", "", 1), Prayer("2", "Job", "", "", 2))),
        PERSONAL_SONGS to """{"personal-a":{"title":"Song","lyrics":"La la","language":"en"}}""",
        "service-draft" to encode(listOf(ServiceItem("Welcome"), ServiceItem("Sermon"), ServiceItem("Blessing"))),
        "theme" to "DARK")

    @Test fun theCopyIsCountedTheWayTheReaderThinksOfIt() {
        assertEquals(BackupSummary(notes = 2, highlights = 2, bookmarks = 1, plans = 1, memoryVerses = 1, prayers = 2, songs = 1, serviceItems = 3),
            backupSummary(copy))
    }

    @Test fun onlyWhatTheCopyHoldsIsListed() {
        val rows = backupSummaryRows(backupSummary(mapOf("marks-engwebp" to setOf("PSA 23:6"), PRAYERS to "[oops")))
        assertEquals(listOf("Bookmarks" to 1), rows)
        assertTrue(backupSummary(mapOf("theme" to "DARK", "reader-size" to 24)).isEmpty)
    }

    @Test fun rowsAreTranslated() {
        Ui.language = "mr"
        assertEquals("टिपा", backupSummaryRows(backupSummary(copy)).first().first)
        assertTrue(("तुमची गीते" to 1) in backupSummaryRows(backupSummary(copy)))
    }
}

class TodayBehindTest {
    @After fun english() { Ui.language = "en" }

    private val today = 20_000L

    @Test fun todayAgreesWithThePlansScreen() {
        assertEquals(0, todayPlanBehind(null, 3, today))           // Plans has not saved a start yet
        assertEquals(0, todayPlanBehind(today - 5, null, today))   // plan complete
        assertEquals(0, todayPlanBehind(today - 4, 3, today))      // one day behind: not offered
        assertEquals(3, todayPlanBehind(today - 6, 3, today))
        assertEquals(0, todayPlanBehind(caughtUpStart(3, today), 3, today))
    }

    @Test fun theLineIsAWholePhrase() {
        assertEquals("3 days behind. Open the plan to catch up.", todayBehindLabel(3))
        Ui.language = "hi"
        assertEquals("3 दिन पीछे। बराबरी पर आने के लिए योजना खोलें।", todayBehindLabel(3))
    }
}
