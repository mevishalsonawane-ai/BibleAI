package org.bibleai

import org.junit.Assert.*
import org.junit.Test

class WorshipSongTest {
    private val hindi = songs.getValue("प्रभु येशू (sample)")

    @Test fun matchesScriptsAndRomanAccents() {
        assertTrue(hindi.matches("PRABHU YĒSHU"))
        assertTrue(hindi.matches("धन्यवाद"))
        assertFalse(hindi.matches("धन्यविद"))
    }

    @Test fun pairsLinesAndPreservesStanzas() {
        val song = hindi.copy(original="नमस्ते\n\nपानी", roman="namaste\n\npaani")
        assertEquals("नमस्ते\nnamaste\n\nपानी\npaani", song.lyrics("Both"))
        assertEquals("namaste\n\npaani", song.lyrics("Roman"))
        assertEquals(song.original, song.copy(roman=null).lyrics("Roman"))
    }
}
