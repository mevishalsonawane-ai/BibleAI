package org.bibleai

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ChapterSwipeTest {
    private val books = linkedMapOf("GEN" to ("Genesis" to 50), "EXO" to ("Exodus" to 40), "OBA" to ("Obadiah" to 1))

    @Test fun movesWithinABook() {
        assertEquals("GEN" to 2, adjacentChapter(books, "GEN", 1, 1))
        assertEquals("EXO" to 9, adjacentChapter(books, "EXO", 10, -1))
    }

    @Test fun crossesIntoTheNeighbouringBook() {
        assertEquals("EXO" to 1, adjacentChapter(books, "GEN", 50, 1))
        assertEquals("GEN" to 50, adjacentChapter(books, "EXO", 1, -1))
        assertEquals("EXO" to 40, adjacentChapter(books, "OBA", 1, -1))
    }

    @Test fun stopsAtBothEndsOfTheBible() {
        assertNull(adjacentChapter(books, "GEN", 1, -1))
        assertNull(adjacentChapter(books, "OBA", 1, 1))
        assertNull(adjacentChapter(books, "REV", 1, 1))
    }

    @Test fun shortDragsDoNotTurnThePage() {
        assertEquals(0, swipeStep(-40f, 100f))
        assertEquals(1, swipeStep(-100f, 100f))
        assertEquals(-1, swipeStep(150f, 100f))
    }
}

class RecentSearchTest {
    @Test fun newestFirstWithoutDuplicates() {
        assertEquals(listOf("Love", "peace"), rememberSearch(listOf("peace", "love"), "Love"))
        assertEquals(listOf("a", "b"), rememberSearch(listOf("a", "b"), "   "))
        assertEquals(6, (1..10).fold(emptyList<String>()) { list, i -> rememberSearch(list, "w$i") }.size)
    }

    @Test fun decodesSavedLines() {
        assertEquals(listOf("grace", "प्रेम"), decodeRecentSearches("grace\n\n प्रेम \n"))
        assertEquals(emptyList<String>(), decodeRecentSearches(null))
        assertEquals(listOf("one two"), rememberSearch(emptyList(), "one\ntwo"))
    }

    @Test fun snippetIndexStaysInsideTheText() {
        // "İ" lowercases to two characters; the match index must still point into the original text.
        val (snippet, at) = searchSnippet("İstanbul and grace", "grace")
        assertEquals("grace", snippet.substring(at, at + 5))
        assertEquals(-1, searchSnippet("text", "").second)
    }
}

class PlanReminderTest {
    @Test fun nextReadingSkipsFinishedDays() {
        val (plan, day) = nextPlanReading("jesus", setOf("MRK 1", "MRK 2"))!!
        assertEquals("jesus", plan.id)
        assertEquals(2, day)
        assertEquals(listOf("MRK 3"), plan.days[day])
    }

    @Test fun nothingForAFinishedOrUnknownPlan() {
        assertNull(nextPlanReading("jesus", (1..16).map { "MRK $it" }.toSet()))
        assertNull(nextPlanReading("no-such-plan", emptySet()))
        assertNull(nextPlanReading(null, emptySet()))
    }

    @Test fun reminderLineNamesThePlanAndDay() {
        assertEquals("Walk through Mark · Day 3: Mark 3", planReminderLine("Walk through Mark", 3, "Mark 3"))
        assertEquals("plan-completed-year", planProgressKey("year"))
    }
}

class JournalReviewTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    @Test fun prayedTodayFollowsTheCalendarDay() {
        assertTrue(prayedToday(at("2026-12-16T07:00"), at("2026-12-16T22:00"), zone))
        // Prayed late last night: the button is ready again this morning, though under 24 hours have passed.
        assertFalse(prayedToday(at("2026-12-15T21:00"), at("2026-12-16T08:00"), zone))
        assertFalse(prayedToday(null, at("2026-12-16T08:00"), zone))
    }

    @Test fun cardsFromARemovedBibleDoNotBlockReview() {
        val gone = MemoryCard("removed", "JHN 3:16", due = 1)
        val here = MemoryCard("engwebp", "PSA 23:1", due = 2)
        assertEquals(listOf(here), reviewable(dueCards(listOf(gone, here), 5), setOf("engwebp")))
    }
}
