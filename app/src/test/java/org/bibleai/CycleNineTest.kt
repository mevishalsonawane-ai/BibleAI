package org.bibleai

import android.view.KeyEvent
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class BlankStageTest {
    @Test fun bAndFullStopBlankTheStageAndBringItBack() {
        assertTrue(blankKey(KeyEvent.KEYCODE_B))
        assertTrue(blankKey(KeyEvent.KEYCODE_PERIOD))
        assertFalse(blankKey(KeyEvent.KEYCODE_PAGE_DOWN))
        assertEquals(true to 0, stageKey(KeyEvent.KEYCODE_B, blank = false))
        assertEquals(false to 0, stageKey(KeyEvent.KEYCODE_PERIOD, blank = true))
    }

    @Test fun whileBlankASlideKeyOnlyBringsTheLyricsBack() {
        // The leader who forgot the stage was blank must not skip a verse.
        assertEquals(false to 0, stageKey(KeyEvent.KEYCODE_PAGE_DOWN, blank = true))
        assertEquals(false to 0, stageKey(KeyEvent.KEYCODE_PAGE_UP, blank = true))
        assertEquals(false to 1, stageKey(KeyEvent.KEYCODE_PAGE_DOWN, blank = false))
        assertEquals(false to -1, stageKey(KeyEvent.KEYCODE_DPAD_LEFT, blank = false))
        // Other keys change nothing.
        assertEquals(true to 0, stageKey(KeyEvent.KEYCODE_A, blank = true))
        assertEquals(false to 0, stageKey(KeyEvent.KEYCODE_A, blank = false))
    }
}

class MemoryPracticeTest {
    @After fun english() { Ui.language = "en" }

    private val cards = listOf(
        MemoryCard("engwebp", "PHP 4:6", 2, due = 100),
        MemoryCard("hin", "JHN 3:16", 5, due = 120),
        MemoryCard("engwebp", "PSA 23:1", 5, due = 130),
    )

    @Test fun practiceTakesEveryInstalledVerseInTheOrderAdded() {
        // Not only the due ones: a verse due in a month is practised too.
        assertEquals(listOf("PHP 4:6", "PSA 23:1"), practiceCards(cards, setOf("engwebp")).map { it.ref })
        assertEquals(3, practiceCards(cards, setOf("engwebp", "hin")).size)
        assertTrue(practiceCards(cards, emptySet()).isEmpty())
    }

    @Test fun practiceWordingIsWholePhrases() {
        assertEquals("Practice · verse 2 of 3", practiceProgress(1, 3))
        assertEquals("You knew all 3 verses.", practiceResult(3, 3))
        assertEquals("You knew 1 of 3 verses.", practiceResult(1, 3))
        assertEquals("You knew it.", practiceResult(1, 1))
        assertEquals("Not yet. Practise it once more.", practiceResult(0, 1))
        Ui.language = "mr"
        assertEquals("तुम्हाला 3 पैकी 2 वचने पाठ होती.", practiceResult(2, 3))
        Ui.language = "hi"
        assertEquals("अभ्यास · वचन 1 / 4", practiceProgress(0, 4))
    }
}

class ChurchLeaveTest {
    @Test fun leavingTheCachedChurchForgetsItsNews() {
        val keys = newsKeysToForget(cachedGroup = 7, group = 7)
        assertTrue("posts-cache" in keys && "posts-group" in keys && CHURCH_SEEN in keys && CHURCH_NOTIFIED in keys)
        // Leaving another church keeps the news of the one Today shows.
        assertTrue(newsKeysToForget(cachedGroup = 7, group = 8).isEmpty())
        assertTrue(newsKeysToForget(cachedGroup = -1, group = -1).isEmpty())
    }

    @Test fun failuresKeepTheServersStatus() {
        assertEquals(404, ChurchException("Not found.", 404).status)
        assertEquals(0, ChurchException("Could not reach the church server.").status)
    }

    @Test fun theRateLimitMessageIsTranslated() {
        Ui.language = "hi"
        try { assertEquals("इस नेटवर्क से बहुत अधिक अनुरोध आए हैं। बाद में फिर कोशिश करें।", serverMessage("Too many requests from this network. Try again later.")) }
        finally { Ui.language = "en" }
    }
}
