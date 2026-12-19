package org.bibleai

import org.junit.Assert.*
import org.junit.Test

class ReadAlongsideTest {
    private fun p(v: String, text: String) = Passage("JHN", 3, v, text)

    @Test fun eachSecondaryVerseAppearsOnceBesideTheFirstOverlappingVerse() {
        val primary = listOf(p("16", "a"), p("17", "b"), p("18", "c"))
        val secondary = listOf(p("16-17", "x"), p("18", "y"))
        assertEquals(mapOf("JHN 3:16" to "x", "JHN 3:18" to "y"), alignVerses(primary, secondary))
    }

    @Test fun bridgedPrimaryVersesGatherEverySecondaryVerse() {
        assertEquals(mapOf("JHN 3:7-8" to "x y"), alignVerses(listOf(p("7-8", "a")), listOf(p("7", "x"), p("8", "y"))))
        assertEquals(emptyMap<String, String>(), alignVerses(listOf(p("1", "a")), emptyList()))
    }
}

class SearchSnippetTest {
    @Test fun marksTheMatchInsideAWindow() {
        val text = "In the beginning God created the heavens and the earth. " + "Word ".repeat(40) + "light shone"
        val (snippet, at) = searchSnippet(text, "LIGHT", radius = 20)
        assertTrue(snippet.startsWith("…")); assertTrue(snippet.endsWith("shone"))
        assertEquals("light", snippet.substring(at, at + 5))
    }

    @Test fun shortVersesAreShownWhole() {
        val (snippet, at) = searchSnippet("Jesus wept.", "wept")
        assertEquals("Jesus wept.", snippet); assertEquals(6, at)
        assertEquals(-1, searchSnippet("Jesus wept.", "love").second)
    }
}

class CycleOneFixesTest {
    @Test fun savedSongsByTitlePointAtTheSongId() {
        val mine = songs.getValue("Amazing Grace").copy(id = "personal-7", title = "Yeshu Mera")
        val catalog = songs + (mine.id to mine)
        assertEquals(setOf("Amazing Grace", "personal-7"), repairFavorites(setOf("Amazing Grace", "Yeshu Mera", "Deleted song"), catalog))
    }

    @Test fun htmlIsNotMistakenForAChurchServer() {
        assertTrue(looksLikeJson(" {\"id\":1}")); assertTrue(looksLikeJson("[]")); assertTrue(looksLikeJson(""))
        assertFalse(looksLikeJson("<!DOCTYPE html><title>Wi-Fi login</title>"))
    }
}
