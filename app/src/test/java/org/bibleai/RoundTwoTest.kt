package org.bibleai

import org.junit.Assert.*
import org.junit.Test

class MemoryTest {
    private val start = MemoryCard("engwebp", "JHN 3:16", 1, 100)

    @Test fun recallMovesUpAndSpacesOut() {
        var c = start
        val gaps = (1..6).map { val before = c.due; c = review(c, true, c.due); c.due - before }
        assertEquals(listOf(2L, 4L, 8L, 16L, 16L, 16L), gaps)
        assertEquals(MASTERED_BOX, c.box)
        assertEquals(6, c.reviews)
    }

    @Test fun aMissReturnsToTomorrow() {
        val missed = review(start.copy(box = 4), false, 200)
        assertEquals(1, missed.box); assertEquals(201, missed.due)
    }

    @Test fun onlyDueCardsAreReviewedOldestFirst() {
        val cards = listOf(start.copy(ref = "a", due = 105), start.copy(ref = "b", due = 99), start.copy(ref = "c", due = 100))
        assertEquals(listOf("b", "c"), dueCards(cards, 100).map { it.ref })
        assertEquals(cards, decodeCards(encodeCards(cards)))
    }

    @Test fun hintsKeepTheFirstLetterAndIndicMarks() {
        assertEquals("F__ G__ s_ l____", firstLetters("For God so loved"))
        assertEquals("प्_______ अ_", firstLetters("प्रार्थना अब"))
    }
}

class PrayerTest {
    @Test fun openRequestsComeFirstLeastRecentlyPrayed() {
        val a = Prayer("a", "Exam", "", "", created = 1, lastPrayed = 50)
        val b = Prayer("b", "Job", "", "Ravi", created = 2)
        val c = Prayer("c", "Healing", "", "", created = 3, answered = 90)
        val d = Prayer("d", "Visa", "", "", created = 4, answered = 95)
        assertEquals(listOf("b", "a", "d", "c"), prayerOrder(listOf(a, b, c, d)).map { it.id })
        assertEquals(listOf(a, b, c, d), decodePrayers(encodePrayers(listOf(a, b, c, d))))
    }
}

class TopicTest {
    @Test fun everyTopicHasFiveValidDistinctReferences() {
        val books = protestantCanon.toMap()
        assertEquals(topics.size, topics.distinctBy { it.name }.size)
        topics.forEach { t ->
            assertEquals(t.name, 5, t.refs.distinct().size)
            t.refs.forEach { ref ->
                val (book, rest) = ref.split(" ")
                assertTrue("$ref in ${t.name}", rest.substringBefore(":").toInt() <= books.getValue(book))
            }
        }
    }
}
