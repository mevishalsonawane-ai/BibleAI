package org.bibleai

import org.junit.Assert.*
import org.junit.Test

class CompanionToolsTest {
    @Test fun presentationKeepsParallelLinesAndStanzaBreaks() {
        val song = WorshipSong("Song","Song","एक\nदो\n\nतीन","ek\ndo\n\nteen","","hi")
        assertEquals(listOf("एक\nek\nदो\ndo","तीन\nteen"),worshipSlides(song,"Both"))
        assertEquals(listOf("ek\ndo","teen"),worshipSlides(song,"Roman"))
    }
    @Test fun localSongEditorRequiresMatchingStanzaBreaks() {
        assertTrue(alignedLyrics("क\n\nख","ka\n\nkha"))
        assertTrue(alignedLyrics("क",""))
        assertFalse(alignedLyrics("क\n\nख","ka\nkha\nend"))
        assertFalse(alignedLyrics("क\nख","ka"))
    }
    @Test fun plansUseStableUniqueChapters() {
        assertEquals(readingPlans.size,readingPlans.distinctBy { it.id }.size)
        readingPlans.forEach { assertEquals(it.chapters,it.chapters.distinct()); assertTrue(it.chapters.all { ref -> ref.matches(Regex("[1-3A-Z][A-Z]{2} [1-9][0-9]*")) }) }
    }
    @Test fun relatedReadingsHonorBridgedVerseLabels() {
        val links=companionsFor(Passage("PHP",4,"6-7",""))
        assertTrue("MAT 6:34" in links)
        assertFalse("PHP 4:6" in links)
        assertTrue(companionsFor(Passage("GEN",1,"1","")).isEmpty())
    }
    @Test fun everyBundledIndicSongHasAlignedRomanLyrics() {
        songs.values.filter { it.languageTag != "en" }.forEach { assertFalse(it.roman.isNullOrBlank()); assertTrue(alignedLyrics(it.original,it.roman!!)) }
    }
}
