package org.bibleai

import org.junit.Assert.*
import org.junit.Test

class MemoryGamesTest {
    private val john = verseWords("For God so loved the world, that he gave his one and only Son, that whoever believes in him should not perish, but have eternal life.")

    @Test fun wordsKeepPunctuationButCompareBare() {
        assertEquals("world,", john[5])
        assertEquals("world", bareWord("world,"))
        assertEquals("loved", wordKey("“Loved”"))
        // Devanagari: the danda is punctuation, the vowel sign belongs to the word.
        assertEquals("है", bareWord("है।"))
        assertEquals("परमेश्वर", bareWord("परमेश्वर,"))
        assertEquals(listOf("a", "b"), verseWords("  a \n  b "))
    }

    @Test fun blanksAreStableSortedAndAvoidTinyWords() {
        val blanks = clozeBlanks(john, seed = 7)
        assertEquals(clozeCount(john.size), blanks.size)
        assertEquals(blanks.sorted(), blanks)
        assertEquals(blanks, clozeBlanks(john, seed = 7))
        assertTrue(blanks.all { wordKey(john[it]).length >= 3 })
        assertEquals(1, clozeCount(3)); assertEquals(4, clozeCount(80))
        // A verse of short words still gets a blank.
        assertEquals(1, clozeBlanks(verseWords("I am he."), seed = 1).size)
    }

    @Test fun optionsHoldTheAnswerOnceAndNoDuplicates() {
        val words = verseWords("The Lord is my shepherd; the Lord is good. The Lord reigns.")
        val answer = words.indexOf("shepherd;")
        repeat(20) { seed ->
            val options = clozeOptions(words, answer, seed)
            assertTrue(options.size <= 4)
            assertEquals(1, options.count { it.lowercase() == "shepherd" })
            assertEquals(options.size, options.map { it.lowercase() }.distinct().size)
            assertTrue(options.none { it.endsWith(";") || it.endsWith(".") })
        }
        // A one-word verse offers only the answer.
        assertEquals(listOf("Jesus"), clozeOptions(verseWords("Jesus wept"), 0, 1, size = 1))
    }

    @Test fun clozeTextHidesUnsolvedBlanksAndKeepsPunctuation() {
        val words = verseWords("Rejoice in the Lord always.")
        val blanks = listOf(0, 4)
        assertEquals("_____ in the Lord _____.", clozeText(words, blanks, 0))
        assertEquals("Rejoice in the Lord _____.", clozeText(words, blanks, 1))
        assertEquals("Rejoice in the Lord always.", clozeText(words, blanks, 2))
    }

    @Test fun tilesCoverTheVerseInAtMostEightPieces() {
        val tiles = orderTiles(john)
        assertTrue(tiles.size <= 8)
        assertEquals(john.joinToString(" "), tiles.joinToString(" "))
        assertEquals(listOf("Jesus", "wept."), orderTiles(verseWords("Jesus wept.")))
        assertTrue(orderTiles(emptyList()).isEmpty())
    }

    @Test fun shuffleIsAPermutationThatNeedsWork() {
        val tiles = orderTiles(john)
        repeat(10) { seed ->
            val order = shuffledTiles(tiles, seed)
            assertEquals(tiles.indices.toList(), order.sorted())
            assertNotEquals(tiles, order.map { tiles[it] })
        }
        assertEquals(listOf(0, 1), shuffledTiles(listOf("amen", "amen"), 3))
    }

    @Test fun repeatedPhrasesAreInterchangeable() {
        val tiles = listOf("holy,", "holy,", "holy")
        assertTrue(isNextTile(tiles, 0, "holy,"))
        assertTrue(isNextTile(tiles, 1, "holy,"))
        assertFalse(isNextTile(tiles, 1, "holy"))
        assertFalse(isNextTile(tiles, 3, "holy"))
    }

    @Test fun verdictCountsMistakes() {
        assertEquals("Well done, no mistakes.", gameVerdict(0))
        assertEquals("Finished with 1 mistake.", gameVerdict(1))
        assertEquals("Finished with 3 mistakes.", gameVerdict(3))
    }
}

class PresentationTest {
    @Test fun textSizeStepsWithinLimits() {
        assertEquals(38, presentTextSize(34, 1))
        assertEquals(30, presentTextSize(34, -1))
        assertEquals(58, presentTextSize(56, 1))
        assertEquals(22, presentTextSize(24, -1))
    }

    @Test fun slidesStayInsideTheSong() {
        assertEquals(1, nextSlide(0, 1, 3))
        assertEquals(2, nextSlide(2, 1, 3))
        assertEquals(0, nextSlide(0, -1, 3))
        assertEquals(0, nextSlide(0, 1, 0))
    }

    @Test fun visibleHeightStopsAtTheNavigationBar() {
        // Dialog window placed under a 136 px status bar; the visible frame ends at 2337 px above the navigation bar.
        assertEquals(2201, visibleHeight(2337, 136))
        assertEquals(0, visibleHeight(100, 200))
    }

    @Test fun clickerKeysTurnSlides() {
        // Android key codes: PAGE_DOWN 93, DPAD_RIGHT 22, SPACE 62, MEDIA_NEXT 87; PAGE_UP 92, DPAD_LEFT 21, MEDIA_PREVIOUS 88; A 29.
        listOf(93, 22, 62, 87).forEach { assertEquals(1, slideStepForKey(it)) }
        listOf(92, 21, 88).forEach { assertEquals(-1, slideStepForKey(it)) }
        assertEquals(0, slideStepForKey(29))
    }
}

class SongReviewTest {
    @Test fun aDamagedPersonalSongDoesNotHideTheOthers() {
        val json = """{"personal-a":{"title":"Good","lyrics":"line one\nline two","language":"en"},
            "personal-b":{"title":"Misaligned","lyrics":"one\ntwo","roman":"only one","language":"hi"},
            "personal-c":{"lyrics":"no title","language":"en"}}"""
        val parsed = parsePersonalSongs(json)
        assertEquals(setOf("personal-a"), parsed.keys)
        assertEquals("Good", parsed.getValue("personal-a").title)
        assertTrue(parsePersonalSongs("not json").isEmpty())
        assertTrue(parsePersonalSongs(null).isEmpty())
    }

    @Test fun aSongIsListedInTheServiceOnce() {
        val items = listOf(ServiceItem("Opening prayer"), ServiceItem("Amazing Grace", target = "Lyrics", key = "Amazing Grace"))
        assertTrue(songInService(items, "Amazing Grace"))
        assertFalse(songInService(items, "personal-1"))
        assertFalse(songInService(listOf(ServiceItem("Amazing Grace", target = "Scripture", key = "Amazing Grace")), "Amazing Grace"))
    }

    @Test fun lyricModeIsFoundWhateverTheInterfaceLanguage() {
        // The saved mode is the English key; the segment labels are translated.
        assertEquals(2, lyricModes.indexOf("Both"))
        assertNotEquals(translate("hi", "Both"), "Both")
    }

    @Test fun blankSongQueriesMatchEverything() {
        val song = songs.values.first()
        assertTrue(song.matches(""))
        assertTrue(song.matches("  "))
        assertTrue(song.matches("GRACE"))
        assertFalse(song.matches("zzzz"))
    }
}
