package org.bibleai

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ReadingPlanTest {
    @Test fun canonHas1189Chapters() {
        assertEquals(66, protestantCanon.size)
        assertEquals(1189, chaptersOf(protestantCanon).size)
        assertEquals(260, chaptersOf(protestantCanon.drop(newTestamentStart)).size)
    }

    @Test fun yearPlanReadsEveryChapterOnceInOrderOver365Days() {
        val year = readingPlans.first { it.id == "year" }
        assertEquals(365, year.days.size)
        assertEquals(chaptersOf(protestantCanon), year.chapters)
        assertTrue(year.days.all { it.size in 3..4 })
    }

    @Test fun progressCountsWholeDays() {
        val plan = readingPlans.first { it.id == "psalms" }
        val firstDay = plan.days[0].toSet()
        assertEquals(1, plan.daysDone(firstDay))
        assertEquals(0, plan.daysDone(firstDay - "PSA 1"))
        assertEquals(1, plan.nextDay(firstDay))
    }

    @Test fun dayLabelsNameTheRange() {
        val ed = Edition("e", "en", "English", "WEB", "Protestant", "", mapOf("PSA" to ("Psalms" to 150), "GEN" to ("Genesis" to 50), "EXO" to ("Exodus" to 40)))
        assertEquals("Psalms 1–5", dayLabel(listOf("PSA 1", "PSA 2", "PSA 3", "PSA 4", "PSA 5"), ed))
        assertEquals("Genesis 50 – Exodus 2", dayLabel(listOf("GEN 50", "EXO 1", "EXO 2"), ed))
        assertEquals("Psalms 23", dayLabel(listOf("PSA 23"), ed))
    }

    @Test fun dailyVersesUseKnownBooks() {
        val books = protestantCanon.toMap()
        dailyVerses.forEach { ref ->
            val (book, rest) = ref.split(" ")
            assertTrue(ref, rest.substringBefore(":").toInt() <= books.getValue(book))
        }
    }
}

class StreakTest {
    private val today = LocalDate.parse("2026-12-15")
    @Test fun countsConsecutiveDaysEndingTodayOrYesterday() {
        assertEquals(3, readingStreak(setOf("2026-12-13", "2026-12-14", "2026-12-15"), today))
        assertEquals(2, readingStreak(setOf("2026-12-13", "2026-12-14"), today))
        assertEquals(0, readingStreak(setOf("2026-12-12"), today))
        assertEquals(1, readingStreak(setOf("2026-12-15", "2026-12-13"), today))
    }
    @Test fun logDropsVeryOldDays() {
        assertEquals(setOf("2026-12-15"), recordReadingDay(setOf("2024-01-01", "junk"), today))
    }
}

class LibraryTest {
    @Test fun gathersNotesHighlightsAndBookmarksInBibleOrder() {
        val prefs = mapOf(
            "note-eng-web-c-JHN 3:16" to "God's love",
            "note-mar-GEN 1:1" to "आरंभ",
            "note-mar-GEN 1:2" to "  ",
            "highlights-mar" to setOf("PSA 23:1", "GEN 1:3"),
            "hlc-mar" to setOf("PSA 23:1=2"),
            "marks-engwebp" to setOf("REV 22:21"),
            "reader-size" to 20,
        )
        val entries = libraryEntries(prefs)
        assertEquals(listOf("GEN 1:1", "GEN 1:3", "PSA 23:1", "JHN 3:16", "REV 22:21"), entries.map { it.ref })
        assertEquals("eng-web-c", entries.first { it.ref == "JHN 3:16" }.edition)
        assertEquals(2, entries.first { it.ref == "PSA 23:1" }.colour)
        assertEquals(0, entries.first { it.ref == "GEN 1:3" }.colour)
        assertEquals("Genesis 1:1\nआरंभ\n\nJohn 3:16\nGod's love", notesAsText(entries) {
            (if (it.book == "GEN") "Genesis" else "John") + " ${it.chapter}:${it.verse}" })
    }
}
