package org.bibleai

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File

private fun post(id: Long, kind: String, responses: Int? = null, mine: Boolean = false) =
    ChurchPost(id, kind, "Post $id", "", 2, "Asha", 1_765_000_000_000, responses, mine)

class ChurchResponseTest {
    @After fun english() { Ui.language = "en" }

    @Test fun summariesSayWhoIsComingOrPraying() {
        assertNull(responseSummary("event", 0, false))
        assertEquals("1 person is coming", responseSummary("event", 1, false))
        assertEquals("4 people are coming", responseSummary("event", 4, false))
        assertEquals("You’re coming", responseSummary("event", 1, true))
        assertEquals("You and 1 other are coming", responseSummary("event", 2, true))
        assertEquals("You and 3 others are coming", responseSummary("event", 4, true))
        assertEquals("You are praying for this", responseSummary("prayer", 1, true))
        assertEquals("You and 2 others are praying", responseSummary("prayer", 3, true))
        assertEquals("2 people are praying", responseSummary("prayer", 2, false))
        assertNull(responseSummary("announcement", 5, false))
    }

    @Test fun summariesAreTranslatedAsWholePhrases() {
        Ui.language = "mr"
        assertEquals("तुम्ही आणि आणखी 3 जण येत आहात", responseSummary("event", 4, true))
        Ui.language = "hi"
        assertEquals("3 लोग प्रार्थना कर रहे हैं", responseSummary("prayer", 3, false))
        assertEquals("मेरा नाम हटाएँ", responseAction("prayer", true))
    }

    @Test fun buttonsSayItOrTakeItBack() {
        assertEquals("I’ll come", responseAction("event", false))
        assertEquals("I can’t come after all", responseAction("event", true))
        assertEquals("I will pray", responseAction("prayer", false))
        assertEquals("Take my name off", responseAction("prayer", true))
    }

    @Test fun theCountChangesAtOnceAndNeverTwice() {
        val event = post(1, "event", 2, false)
        assertEquals(post(1, "event", 3, true), withResponse(event, true))
        assertEquals(post(1, "event", 3, true), withResponse(withResponse(event, true), true))
        assertEquals(post(1, "event", 2, false), withResponse(withResponse(event, true), false))
        assertEquals(0, withResponse(post(1, "event", 0, true), false).responses)
        // An older server sends no count: nothing to change.
        assertEquals(post(1, "event"), withResponse(post(1, "event"), true))
    }

    @Test fun onlyEventsAndPrayersOnACountingServerTakeResponses() {
        assertTrue(takesResponses(post(1, "event", 0)))
        assertTrue(takesResponses(post(1, "prayer", 0)))
        assertFalse(takesResponses(post(1, "prayer")))
        assertFalse(takesResponses(post(1, "announcement", 0)))
    }

    @Test fun replacingAPostKeepsTheOrder() {
        val list = listOf(post(3, "event", 0), post(2, "prayer", 0), post(1, "announcement"))
        assertEquals(listOf(3L, 2L, 1L), replacePost(list, post(2, "prayer", 1, true)).map { it.id })
        assertEquals(1, replacePost(list, post(2, "prayer", 1, true))[1].responses)
    }

    @Test fun prayersMarkedOnThePhoneAreCarriedOverOnce() {
        val posts = listOf(post(5, "prayer", 1, false), post(6, "prayer", 2, true), post(7, "prayer"), post(8, "event", 0))
        assertEquals(listOf(5L), prayersToCarryOver(posts, setOf("5", "6", "7", "8")).map { it.id })
        assertTrue(prayersToCarryOver(posts, emptySet()).isEmpty())
    }

    @Test fun countsSurviveTheOfflineCache() {
        val list = listOf(post(1, "event", 3, true), post(2, "announcement"))
        assertEquals(list, decodePosts(encodePosts(list)))
        // A cache written before counts existed still reads.
        val old = """[{"id":4,"kind":"prayer","title":"Exams","body":"","authorId":2,"author":"Asha","createdAt":1}]"""
        assertNull(decodePosts(old).single().responses)
        assertFalse(decodePosts(old).single().mine)
    }
}

class ChurchClientReviewTest {
    @After fun english() { Ui.language = "en" }

    @Test fun rolesAreShownInTheReadersLanguage() {
        assertEquals("Admin", roleLabel("ADMIN"))
        assertEquals("Can publish", roleLabel("CONTRIBUTOR"))
        assertEquals("Member", roleLabel("MEMBER"))
        Ui.language = "mr"
        assertEquals("प्रशासक", roleLabel("ADMIN"))
    }

    @Test fun serverMessagesAreTranslatedWhenKnown() {
        Ui.language = "hi"
        assertEquals("यह आमंत्रण कोड मौजूद नहीं है।", serverMessage("This invite code does not exist."))
        assertEquals("Something new from a newer server.", serverMessage("Something new from a newer server."))
    }

    /** Every fixed message the church server sends has a Hindi and Marathi translation. */
    @Test fun everyServerMessageIsTranslated() {
        val dir = listOf(File("../server/src/main/kotlin"), File("server/src/main/kotlin")).first { it.isDirectory }
        val messages = dir.walk().filter { it.extension == "kt" }.flatMap { f ->
            Regex("""(?:ApiException\(\d+,|ApiError\()\s*"((?:[^"\\$]|\\.)*)"""").findAll(f.readText()).map { it.groupValues[1] }
        }.toSet()
        assertTrue(messages.size > 15)
        for ((name, table) in listOf("Hindi" to hindi, "Marathi" to marathi)) {
            val missing = messages.filter { it !in table }
            assertTrue("$name is missing server messages: $missing", missing.isEmpty())
        }
    }

    @Test fun largeAnswersAreRefused() {
        assertEquals("[]", readCapped(ByteArrayInputStream("[]".toByteArray())))
        assertEquals("प्रार्थना", readCapped(ByteArrayInputStream("प्रार्थना".toByteArray())))
        assertThrows(ChurchException::class.java) { readCapped(ByteArrayInputStream(ByteArray(10_000)), max = 9_999) }
        assertEquals(10_000, readCapped(ByteArrayInputStream(ByteArray(10_000)), max = 10_000).length)
    }
}

class FirstLetterFieldTest {
    @Test fun onlyTheNewLettersAreTaken() {
        assertEquals("I" to null, newlyTyped("", "I"))
        assertEquals("nba" to 'I', newlyTyped("I", "Inba"))
        // Deleting or a keyboard's correction adds nothing.
        assertEquals("" to null, newlyTyped("Inb", "In"))
        assertEquals("" to null, newlyTyped("Inb", "Inx"))
    }

    @Test fun lettersTypedOneByOneShowTheVerse() {
        val words = verseWords("In nothing be anxious, but in everything")
        var field = ""; var shown = nextWordToType(words, 0)
        for (c in "Inba") {
            val (added, before) = newlyTyped(field, field + c)
            field += c
            shown = typeFirstLetters(words, shown, added, before).shown
        }
        assertEquals(4, shown)
    }

    @Test fun aConjunctTypedLetterByLetterCountsOnce() {
        val words = verseWords("प्रेम धीरजवन्त है")
        var field = ""; var shown = 0; var mistake = false
        for (c in "प्रध") {
            val (added, before) = newlyTyped(field, field + c)
            field += c
            typeFirstLetters(words, shown, added, before).let { shown = it.shown; mistake = mistake || it.mistake }
        }
        assertEquals(2, shown); assertFalse(mistake)
    }
}
