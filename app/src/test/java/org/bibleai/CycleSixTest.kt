package org.bibleai

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class SongSetTest {
    private val grace = WorshipSong("Amazing Grace", "Amazing Grace", "Line one\nLine two\nLine three", null, "", "en")
    private val stuti = WorshipSong("तुझी स्तुती", "Tujhi stuti", "प्रभू, तुझी स्तुती गातो\nतुझ्या प्रेमात शांती लाभते",
        "Prabhu, tujhi stuti gato\nTujhya premat shanti labhate", "", "mr")
    private val mine = WorshipSong("My song", "", "Only line", null, "", "en", id = "personal-1")
    private val catalog = listOf(grace, stuti, mine).associateBy { it.id }

    @Test fun slidesRunThroughEverySongInTurn() {
        val slides = setSlides(listOf(grace, stuti), "Original")
        // Amazing Grace: two slides (2 + 1 lines); the refrain: one slide.
        assertEquals(listOf(0, 0, 1), slides.map { it.song })
        assertEquals(listOf(0, 1, 0), slides.map { it.number })
        assertEquals(listOf(2, 2, 1), slides.map { it.count })
        assertEquals("Line three", slides[1].text)
        assertEquals(setSlides(listOf(stuti), "Original").single().text, slides[2].text)
    }

    @Test fun aSongWithoutLyricsStillShowsItsTitle() {
        val empty = WorshipSong("Silent", "", "", null, "", "en")
        assertEquals(listOf("Silent"), setSlides(listOf(empty), "Both").map { it.text })
    }

    @Test fun serviceSongsKeepTheServiceOrderAndFindOlderTitleKeys() {
        val items = listOf(ServiceItem("Opening prayer"),
            ServiceItem("My song", target = "Lyrics", key = "personal-1"),
            ServiceItem("Psalm 23:1", target = "Scripture", key = "PSA 23:1", edition = "engwebp"),
            ServiceItem("Amazing Grace", target = "Lyrics", key = "Amazing Grace"),
            ServiceItem("Deleted", target = "Lyrics", key = "personal-gone"))
        assertEquals(listOf("personal-1", "Amazing Grace"), serviceSongs(items, catalog).map { it.id })
        // A bundled song listed by its title, where the catalog key differs (as after a rename of the key scheme).
        assertEquals(listOf(stuti), serviceSongs(listOf(ServiceItem("x", target = "Lyrics", key = "तुझी स्तुती")), mapOf("other-key" to stuti)))
    }

    @Test fun publishedOrderWinsOverTheDraft() {
        val draft = listOf(ServiceItem("A"))
        val published = listOf(ServiceItem("B"))
        assertEquals(published, serviceToPresent(published, draft))
        assertEquals(draft, serviceToPresent(null, draft))
        assertEquals(draft, serviceToPresent(emptyList(), draft))
    }

    @Test fun nextSongJumpsToItsFirstSlide() {
        val slides = setSlides(listOf(grace, stuti, mine), "Original")
        assertEquals(2, nextSongStart(slides, 0))
        assertEquals(2, nextSongStart(slides, 1))
        assertEquals(3, nextSongStart(slides, 2))
        // The last song has no next song.
        assertEquals(3, nextSongStart(slides, 3))
        assertEquals(5, nextSongStart(slides, 5))
    }

    @Test fun upNextOnlyOnTheLastSlideOfASong() {
        val slides = setSlides(listOf(grace, stuti, mine), "Original")
        assertNull(upNext(slides, 0))
        assertEquals(1, upNext(slides, 1))
        assertEquals(2, upNext(slides, 2))
        assertNull(upNext(slides, 3))
        assertNull(upNext(emptyList(), 0))
    }
}

class TodayReviewTest {
    private val today = LocalDate.of(2026, 12, 17)
    private fun days(vararg back: Long) = back.map { today.minusDays(it).toString() }.toSet()

    @Test fun streakMessageDoesNotClaimTodaysReadingBeforeItHappens() {
        Ui.language = "en"
        assertNull(streakMessage(emptySet(), today))
        assertEquals("You read today. Come back tomorrow to start a streak.", streakMessage(days(0), today))
        assertEquals("3 days of reading in a row", streakMessage(days(0, 1, 2), today))
        assertEquals("You read yesterday. Read today to start a streak.", streakMessage(days(1), today))
        assertEquals("2 days in a row. Read today to keep it going.", streakMessage(days(1, 2), today))
        // Two days ago only: the streak is over.
        assertNull(streakMessage(days(2), today))
    }

    @Test fun reviewCountLeavesOutVersesFromRemovedBibles() {
        val day = today.toEpochDay()
        val cards = listOf(MemoryCard("engwebp", "JHN 3:16", 1, day), MemoryCard("removed", "PSA 23:1", 1, day),
            MemoryCard("engwebp", "PHP 4:6", 2, day + 3))
        assertEquals(1, reviewCount(cards, day, setOf("engwebp")))
        // While the Bibles are loading nothing is known to be missing yet.
        assertEquals(2, reviewCount(cards, day, emptySet()))
    }
}
