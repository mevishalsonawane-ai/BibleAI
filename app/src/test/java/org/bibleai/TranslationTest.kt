package org.bibleai

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Every interface string must exist in Hindi and Marathi, with the same placeholders. */
class TranslationTest {
    private fun unescape(s: String) = s.replace("\\n", "\n").replace("\\\"", "\"").replace("\\$", "$").replace("\\\\", "\\")

    private val codeKeys: Set<String> by lazy {
        val dir = listOf(File("src/main/java/org/bibleai"), File("app/src/main/java/org/bibleai")).first { it.isDirectory }
        val pattern = Regex("""\bt\("((?:[^"\\]|\\.)*)"""")
        dir.listFiles { f -> f.extension == "kt" }!!.flatMap { f -> pattern.findAll(f.readText()).map { unescape(it.groupValues[1]) }.toList() }.toSet()
    }

    private val dataKeys: Set<String> get() = buildSet {
        topics.forEach { add(it.name); add(it.group) }
        readingPlans.forEach { add(it.title); add(it.short); add(it.detail) }
        addAll(highlightNames); CardStyle.entries.forEach { add(it.label) }
        serviceActivities.forEach { (group, items) -> add(group); addAll(items) }
        serviceOutlines.forEach { (name, items) -> add(name); addAll(items) }
        addAll(assignmentChoices(emptyList()))
        addAll(listOf("Today", "Bible", "Songs", "Study", "Church", "Settings", "Lyrics", "Reading plans", "My notes",
            "Prayer journal", "Memory verses", "Link content", "Choose a song", "Choose a Bible passage", "Other", "Custom activity",
            "Book", "Chapter", "Verse"))
    }

    private fun placeholders(s: String) = Regex("""\{\d}|%02d""").findAll(s).map { it.value }.sorted().toList()

    @Test fun sourceScanFindsTheStrings() {
        assertTrue(codeKeys.size > 300)
        assertTrue("Join {0} in Divine Harmony.\nServer: {1}\nInvite code: {2}" in codeKeys)
    }

    @Test fun hindiAndMarathiCoverEveryString() {
        for ((name, table) in listOf("Hindi" to hindi, "Marathi" to marathi)) {
            val missing = (codeKeys + dataKeys).filter { it !in table }.sorted()
            assertTrue("$name is missing ${missing.size}: $missing", missing.isEmpty())
        }
    }

    @Test fun placeholdersSurviveTranslation() {
        for ((name, table) in listOf("Hindi" to hindi, "Marathi" to marathi)) {
            val bad = table.filter { (en, tr) -> placeholders(en) != placeholders(tr) }.keys
            assertTrue("$name placeholders differ: $bad", bad.isEmpty())
        }
    }

    @Test fun lookupFillsArgumentsAndFallsBackToEnglish() {
        assertEquals("लगातार 5 दिन से पढ़ रहे हैं", translate("hi", "{0} days of reading in a row", 5))
        assertEquals("सलग 5 दिवस वाचन", translate("mr", "{0} days of reading in a row", 5))
        assertEquals("Not translated 7", translate("mr", "Not translated {0}", 7))
        assertEquals("Today", translate("en", "Today"))
    }

    @Test fun appLanguageFollowsTheBibleUnlessChosen() {
        assertEquals("mr", Ui.resolve("auto", "mr"))
        assertEquals("en", Ui.resolve("auto", "ta"))
        assertEquals("hi", Ui.resolve("hi", "ta"))
        assertEquals("en", Ui.resolve("en", "mr"))
    }
}
