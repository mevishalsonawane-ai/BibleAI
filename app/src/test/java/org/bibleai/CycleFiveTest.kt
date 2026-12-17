package org.bibleai

import org.junit.Assert.*
import org.junit.Test

class SearchOptionsTest {
    private val verse = "For God so loved the world, that he gave his one and only Son"
    private fun found(text: String, query: String, options: SearchOptions = SearchOptions()) =
        searchMatches(text, query, options).map { text.substring(it.first, it.last + 1) }

    @Test fun everyWordInAnyOrderByDefault() {
        assertEquals(listOf("God", "world"), found(verse, "world god"))
        assertTrue(found(verse, "world heaven").isEmpty())
        // A single word behaves as before.
        assertEquals(listOf("loved"), found(verse, "loved"))
    }

    @Test fun exactPhraseNeedsTheWordsTogetherAndInOrder() {
        val phrase = SearchOptions(phrase = true)
        assertEquals(listOf("so loved"), found(verse, "so   loved", phrase))
        assertTrue(found(verse, "loved so", phrase).isEmpty())
        assertTrue(found(verse, "god world", phrase).isEmpty())
    }

    @Test fun wholeWordsSkipLongerWords() {
        val whole = SearchOptions(wholeWords = true)
        assertTrue(found(verse, "love", whole).isEmpty())
        assertEquals(listOf("love"), found(verse, "love"))
        // The first whole-word occurrence is found even after a partial one.
        assertEquals(listOf("one"), found("Someone came, and one stayed", "one", whole))
        assertEquals(18, searchMatches("Someone came, and one stayed", "one", whole).single().first)
        // Punctuation ends a word.
        assertEquals(listOf("Lord"), found("the Lord's prayer", "lord", whole))
    }

    @Test fun wholeWordsKeepDevanagariVowelSignsInTheWord() {
        val whole = SearchOptions(wholeWords = true)
        // "प्रेम" inside "प्रेमाने" is not a whole word; on its own, before the danda, it is.
        assertTrue(searchMatches("देवाने प्रेमाने दिले", "प्रेम", whole).isEmpty())
        assertEquals(1, searchMatches("देव प्रेम आहे।", "प्रेम", whole).size)
        // "देव" must not match the start of "देवाने" (the vowel sign belongs to the word).
        assertEquals(listOf(0), occurrences("देव देवाने", "देव", whole = true))
        assertEquals(listOf(0, 4), occurrences("देव देवाने", "देव", whole = false))
    }

    @Test fun matchesAreMergedAndInTextOrder() {
        assertEquals(listOf(0..4, 6..8, 10..14), searchMatches("grace and peace", "peace grace and", SearchOptions()))
        // Overlapping words become one highlight.
        assertEquals(listOf(0..4), searchMatches("grace", "race grace", SearchOptions()))
        assertEquals(emptyList<IntRange>(), searchMatches("text", "   ", SearchOptions()))
    }

    @Test fun databaseTermsMatchTheMode() {
        assertEquals(listOf("one", "another"), searchTerms(" one  another ", SearchOptions()))
        assertEquals(listOf("one another"), searchTerms(" one  another ", SearchOptions(phrase = true)))
        assertEquals(emptyList<String>(), searchTerms("  ", SearchOptions(phrase = true)))
    }

    @Test fun snippetKeepsEveryHighlightInsideTheWindow() {
        val text = "a".repeat(100) + " grace " + "b".repeat(20) + " peace " + "c".repeat(200)
        val (snippet, ranges) = searchSnippetRanges(text, searchMatches(text, "peace grace", SearchOptions()), radius = 40)
        assertTrue(snippet.startsWith("…") && snippet.endsWith("…"))
        assertEquals(listOf("grace", "peace"), ranges.map { snippet.substring(it.first, it.last + 1) })
        // A match beyond the window is left out rather than pointing past the end.
        val far = "grace " + "x".repeat(300) + " peace"
        val (s2, r2) = searchSnippetRanges(far, searchMatches(far, "grace peace", SearchOptions()), radius = 20)
        assertEquals(listOf("grace"), r2.map { s2.substring(it.first, it.last + 1) })
        assertEquals("plain" to emptyList<IntRange>(), searchSnippetRanges("plain", emptyList()))
    }

    @Test fun searchLabelsAreTranslated() {
        assertEquals("पूर्ण शब्द", translate("mr", "Whole words"))
        assertEquals("पूरा वाक्यांश", translate("hi", "Exact phrase"))
    }
}

class ChurchUnreadTest {
    private fun post(id: Long, author: Long = 7) = ChurchPost(id, "announcement", "Post $id", "", author, "Pastor Thomas", id * 1000)

    @Test fun aNewNotificationListsEveryUnreadPost() {
        // Posts 3 and 4 were announced but not opened; post 5 arrives: all three are listed, so 3 and 4 are not lost.
        val posts = (1L..5L).map { post(it) }
        assertEquals(listOf(3L, 4L, 5L), postsToAnnounce(posts, seen = 2, notified = 4, me = 42).map { it.id })
    }

    @Test fun nothingIsAnnouncedTwice() {
        val posts = (1L..4L).map { post(it) }
        assertTrue(postsToAnnounce(posts, seen = 2, notified = 4, me = 42).isEmpty())
        // Only my own post is newer: nothing to say.
        assertTrue(postsToAnnounce(posts + post(5, author = 42), seen = 2, notified = 4, me = 42).isEmpty())
        // Before the first look nothing is announced.
        assertTrue(postsToAnnounce(posts, seen = -1, notified = -1, me = 42).isEmpty())
    }

    @Test fun openingTheChurchScreenResetsWhatCounts() {
        // Seen moved past the last notification: a later post is announced on its own.
        val posts = (1L..6L).map { post(it) }
        assertEquals(listOf(6L), postsToAnnounce(posts, seen = 5, notified = 4, me = 42).map { it.id })
    }

    @Test fun badgeAndSpokenCount() {
        assertEquals("3", unreadBadge(3))
        assertEquals("9+", unreadBadge(12))
        assertEquals("1 new post from your church", unreadDescription(1))
        assertEquals("4 new posts from your church", unreadDescription(4))
        assertEquals("तुमच्या मंडळीकडून 1 नवीन सूचना", translate("mr", "1 new post from your church"))
        assertEquals("नया · Healing", translate("hi", "New · {0}", "Healing"))
    }

    @Test fun onlyNotificationAndWidgetLinksRestartTheScreens() {
        assertTrue(opensLink(DAILY_LINK))
        assertTrue(opensLink(CHURCH_LINK))
        assertFalse(opensLink("android.intent.action.MAIN"))
        assertFalse(opensLink(null))
    }
}
