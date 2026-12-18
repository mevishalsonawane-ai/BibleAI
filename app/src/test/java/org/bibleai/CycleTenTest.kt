package org.bibleai

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class ReaderReviewTest {
    @After fun english() { Ui.language = "en" }

    private val books = linkedMapOf("GEN" to ("Genesis" to 50), "PSA" to ("Psalms" to 150), "JHN" to ("John" to 21))

    @Test fun aReferenceLeadsToBookChapterAndVerse() {
        assertEquals(Triple("JHN", 3, "16"), passageTarget(books, "JHN 3:16"))
        assertEquals(Triple("PSA", 23, "1-2"), passageTarget(books, "PSA 23:1-2"))
        // No verse: the chapter's first verse.
        assertEquals(Triple("PSA", 23, "1"), passageTarget(books, "PSA 23"))
    }

    @Test fun aReferenceThisBibleCannotOpenIsIgnoredInsteadOfClosingTheApp() {
        // Before: "JHN x:1" threw while parsing the chapter, and a book this Bible lacks (Tobit in a Protestant Bible) threw on lookup.
        assertNull(passageTarget(books, "JHN x:1"))
        assertNull(passageTarget(books, "TOB 1:1"))
        assertNull(passageTarget(books, ""))
        assertNull(passageTarget(books, "JHN 0:1"))
        // A chapter past the end of the book is kept inside it.
        assertEquals(Triple("JHN", 21, "1"), passageTarget(books, "JHN 40:1"))
    }

    @Test fun talkBackHearsHighlightsAndBookmarksAsWords() {
        assertEquals("", verseState(highlighted = false, bookmarked = false, current = false))
        assertEquals("Highlighted, Bookmarked", verseState(highlighted = true, bookmarked = true, current = false))
        assertEquals("You are here", verseState(highlighted = false, bookmarked = false, current = true))
        Ui.language = "hi"
        assertEquals("हाइलाइट किया हुआ", verseState(highlighted = true, bookmarked = false, current = false))
    }
}

class ReaderUndoTest {
    @Test fun emptyingAWrittenNoteDeletesIt() {
        assertTrue(noteDeleted("Comfort in the valley", ""))
        assertTrue(noteDeleted("Comfort in the valley", "   "))
        assertFalse(noteDeleted("Comfort", "Comfort, and courage"))
        // Saving an empty note where there was none deletes nothing, so there is nothing to undo.
        assertFalse(noteDeleted(null, ""))
        assertFalse(noteDeleted("  ", ""))
    }

    @Test fun undoBringsTheNoteBackUnlessANewOneWasWritten() {
        assertEquals("Comfort", restoredNote(null, "Comfort"))
        assertEquals("Comfort", restoredNote("", "Comfort"))
        assertNull(restoredNote("A new note", "Comfort"))
        assertNull(restoredNote(null, null))
    }

    @Test fun aDeletedSongsHeartComesBackWithIt() {
        assertEquals(setOf("a", "mine-1"), favoritesAfterUndo(setOf("a"), "mine-1", wasFavorite = true))
        assertEquals(setOf("a"), favoritesAfterUndo(setOf("a"), "mine-1", wasFavorite = false))
        // Saved again meanwhile: still once.
        assertEquals(setOf("mine-1"), favoritesAfterUndo(setOf("mine-1"), "mine-1", wasFavorite = true))
    }
}

class PractiseMissedTest {
    @After fun english() { Ui.language = "en" }

    private val cards = listOf(
        MemoryCard("engwebp", "PHP 4:6", 2, due = 100),
        MemoryCard("mar", "JHN 3:16", 5, due = 120),
        MemoryCard("engwebp", "JHN 3:16", 5, due = 125),
        MemoryCard("engwebp", "PSA 23:1", 5, due = 130),
    )
    private val installed = setOf("engwebp", "mar")

    @Test fun anEmptyRoundMeansEveryVerse() {
        assertEquals(4, practiceRound(cards, installed, emptyList()).size)
        assertEquals(3, practiceRound(cards, setOf("engwebp"), emptyList()).size)
    }

    @Test fun theMissedRoundHasOnlyTheMissedVersesInTheOrderAdded() {
        val missed = listOf("engwebp|PSA 23:1", "mar|JHN 3:16")
        assertEquals(listOf("mar|JHN 3:16", "engwebp|PSA 23:1"), practiceRound(cards, installed, missed).map(::practiceKey))
        // The same reference in another Bible is a different verse to practise.
        assertFalse(practiceRound(cards, installed, missed).any { it.edition == "engwebp" && it.ref == "JHN 3:16" })
    }

    @Test fun aVerseRemovedOrUninstalledDropsOutOfTheRound() {
        val missed = listOf("engwebp|PHP 4:6", "mar|JHN 3:16")
        assertEquals(listOf("engwebp|PHP 4:6"), practiceRound(cards, setOf("engwebp"), missed).map(::practiceKey))
        assertEquals(listOf("mar|JHN 3:16"), practiceRound(cards.drop(1), installed, missed).map(::practiceKey))
    }

    @Test fun theButtonIsAWholePhrase() {
        assertEquals("Practise the verse I missed", practiseMissedLabel(1))
        assertEquals("Practise the 3 verses I missed", practiseMissedLabel(3))
        Ui.language = "mr"
        assertEquals("जी 3 वचने आठवली नाहीत त्यांचा सराव करा", practiseMissedLabel(3))
    }
}
