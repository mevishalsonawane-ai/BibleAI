package org.bibleai

import org.junit.Assert.*
import org.junit.Test

class StudyTest {
    @Test fun comparesCombinedVerseLabels() {
        assertTrue(overlaps("5-7", "7-8"))
        assertTrue(overlaps("4", "3-5"))
        assertFalse(overlaps("4-5", "6"))
    }
    @Test fun extractsTermsAndPreservesIndicMarks() {
        assertEquals(listOf("love","दया"), studyTerms("What does the Bible say about love, love, दया?"))
        assertTrue(studyTerms("what is it?").isEmpty())
    }
}
