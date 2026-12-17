package org.bibleai

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class FirstLetterGameTest {
    private val verse = verseWords("For God so loved the world, — that he gave")

    @Test fun firstLetterIgnoresPunctuationAndCase() {
        assertEquals("l", firstLetter("Loved,"))
        assertEquals("w", firstLetter("“world”"))
        assertEquals("", firstLetter("—"))
        assertEquals("प", firstLetter("प्रेम।"))
        assertEquals("आ", firstLetter("आत्मा"))
    }

    @Test fun eachRightLetterShowsTheNextWord() {
        val one = typeFirstLetters(verse, 0, "F")
        assertEquals(FirstLetterStep(1, false), one)
        assertEquals(FirstLetterStep(2, false), typeFirstLetters(verse, one.shown, "g"))
    }

    @Test fun aWrongLetterStopsAndCountsOnce() {
        assertEquals(FirstLetterStep(1, true), typeFirstLetters(verse, 0, "fxg"))
    }

    @Test fun aWordWithoutLettersIsShownWithTheWordBeforeIt() {
        // "world," is word 5; the lone dash after it needs no typing, so the next word to type is "that".
        val step = typeFirstLetters(verse, 5, "w")
        assertEquals(7, step.shown)
        assertEquals(verse.size, typeFirstLetters(verse, step.shown, "t h g").shown)
    }

    @Test fun spacesAndPunctuationTypedAreIgnored() {
        assertEquals(FirstLetterStep(3, false), typeFirstLetters(verse, 0, "f, g. s"))
    }

    @Test fun devanagariConjunctsCountOnce() {
        val marathi = verseWords("प्रभू प्रीती करतो")
        // Typed as one cluster in a single keystroke …
        assertEquals(FirstLetterStep(1, false), typeFirstLetters(marathi, 0, "प्र"))
        // … or letter by letter: the र after the virama of the previous keystroke is not the next word.
        val p = typeFirstLetters(marathi, 0, "प")
        assertEquals(FirstLetterStep(1, false), typeFirstLetters(marathi, p.shown, "्", 'प'))
        assertEquals(FirstLetterStep(1, false), typeFirstLetters(marathi, 1, "र", '्'))
        assertEquals(FirstLetterStep(2, false), typeFirstLetters(marathi, 1, "प"))
        // A vowel sign typed on its own is ignored.
        assertEquals(FirstLetterStep(2, false), typeFirstLetters(marathi, 2, "ी"))
        assertEquals(FirstLetterStep(3, false), typeFirstLetters(marathi, 2, "क"))
    }

    @Test fun typingPastTheEndIsHarmless() {
        assertEquals(FirstLetterStep(verse.size, false), typeFirstLetters(verse, verse.size, "x"))
    }

    @Test fun onlyAMistakeFreeGameCountsAsKnown() {
        assertTrue(gameCountsAsKnown(0))
        assertFalse(gameCountsAsKnown(1))
    }
}

class PresentationCreditTest {
    private val grace = WorshipSong("Amazing Grace", "Amazing Grace", "Line one\nLine two\nLine three", null,
        " John Newton · public domain ", "en")
    private val mine = WorshipSong("My song", "", "Only line", null, "", "en", id = "personal-1")

    @Test fun creditShowsOnEachSongsFirstSlideOnly() {
        val slides = setSlides(listOf(grace, mine), "Original")
        val songs = listOf(grace, mine)
        assertEquals(listOf("John Newton · public domain", "", ""), slides.map { slideCredit(it, songs[it.song]) })
    }
}

class StudyReviewTest {
    @Test fun importFailuresAreExplainedInPlainWords() {
        assertEquals("The selected file could not be opened.", modelImportMessage(ModelImportException(ModelImportProblem.CANNOT_OPEN)))
        assertTrue(modelImportMessage(ModelImportException(ModelImportProblem.NOT_A_MODEL)).contains(".litertlm"))
        val full = "There is not enough free space on this phone for this model. Free some space and try again."
        assertEquals(full, modelImportMessage(ModelImportException(ModelImportProblem.NO_SPACE)))
        // A disk that fills up during the copy says the same, not the raw system message.
        assertEquals(full, modelImportMessage(IOException("write failed: ENOSPC (No space left on device)")))
        assertEquals("The model could not be imported.", modelImportMessage(IOException("EIO")))
        assertEquals("The model could not be imported.", modelImportMessage(IllegalStateException()))
    }

    @Test fun spaceIsCheckedWithAMarginWhenTheSizeIsKnown() {
        val gb = 1024L * 1024 * 1024
        assertTrue(enoughSpaceForModel(gb, 2 * gb))
        assertFalse(enoughSpaceForModel(gb, gb + 10))
        assertTrue(enoughSpaceForModel(null, 0))
        assertTrue(enoughSpaceForModel(-1, 0))
    }

    @Test fun anInterruptedAnswerIsWrittenAgain() {
        assertTrue(needsAnswer(finished = false))
        assertFalse(needsAnswer(finished = true))
    }
}
