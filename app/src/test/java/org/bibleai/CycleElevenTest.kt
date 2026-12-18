package org.bibleai

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class VerseCopyTest {
    @Test fun aCopiedVerseCarriesItsReferenceAndBible() {
        assertEquals("For God so loved the world.\n— John 3:16 (World English Bible)",
            verseShareText("For God so loved the world. ", "John 3:16", "World English Bible"))
    }
}

class LastPracticeTest {
    @After fun english() { Ui.language = "en" }

    private val john = MemoryCard("engwebp", "JHN 3:16", due = 0)
    private val psalm = MemoryCard("engwebp", "PSA 23:1", due = 0)
    private val psalmHindi = MemoryCard("hinirv", "PSA 23:1", due = 0)

    @Test fun eachVerseKeepsHowItWentLastTime() {
        var results = withPracticeResult(emptyMap(), practiceKey(john), true, listOf(john, psalm))
        results = withPracticeResult(results, practiceKey(psalm), false, listOf(john, psalm))
        assertEquals(mapOf("engwebp|JHN 3:16" to true, "engwebp|PSA 23:1" to false), results)
        // A later round replaces the earlier answer.
        results = withPracticeResult(results, practiceKey(psalm), true, listOf(john, psalm))
        assertEquals(true, results[practiceKey(psalm)])
    }

    @Test fun theSameReferenceInAnotherBibleIsAnotherVerse() {
        val results = withPracticeResult(emptyMap(), practiceKey(psalm), false, listOf(psalm, psalmHindi))
        assertNull(results[practiceKey(psalmHindi)])
    }

    @Test fun removedVersesAreForgotten() {
        val results = withPracticeResult(mapOf(practiceKey(john) to true), practiceKey(psalm), true, listOf(psalm))
        assertEquals(setOf(practiceKey(psalm)), results.keys)
    }

    @Test fun resultsSurviveSavingAndUnreadableOnesAreIgnored() {
        val results = mapOf("engwebp|JHN 3:16" to true, "hinirv|PSA 23:1" to false)
        assertEquals(results, decodePracticeResults(encodePracticeResults(results)))
        assertEquals(emptyMap<String, Boolean>(), decodePracticeResults(null))
        assertEquals(emptyMap<String, Boolean>(), decodePracticeResults("not json"))
    }

    @Test fun theLabelSaysHowItWent() {
        assertEquals("Last practice: knew it", lastPracticeLabel(true))
        assertEquals("Last practice: missed", lastPracticeLabel(false))
        assertNull(lastPracticeLabel(null))
        Ui.language = "mr"
        assertEquals("मागील सराव: आठवले नाही", lastPracticeLabel(false))
    }
}

class AccessibilityReviewTest {
    @After fun english() { Ui.language = "en" }

    @Test fun eachSongsHeartButtonNamesTheSong() {
        assertEquals("Save “Amazing Grace”", songSaveLabel("Amazing Grace", saved = false))
        assertEquals("Remove “Amazing Grace” from saved", songSaveLabel("Amazing Grace", saved = true))
        Ui.language = "hi"
        assertEquals("“तुझी स्तुती” सहेजें", songSaveLabel("तुझी स्तुती", saved = false))
    }

    @Test fun aRowsButtonGoesUnderItsTextWithALargeFont() {
        assertFalse(trailingBelow(1f))
        assertFalse(trailingBelow(1.3f))
        assertTrue(trailingBelow(1.5f))
        assertTrue(trailingBelow(2f))
    }
}
