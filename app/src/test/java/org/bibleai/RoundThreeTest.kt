package org.bibleai

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class ChurchNewsTest {
    private fun post(id: Long, kind: String, created: Long, body: String = "") = ChurchPost(id, kind, "t$id", body, 1, "Pastor", created)
    private val hour = 3_600_000L

    @Test fun nextUpcomingEventWinsOverAnnouncements() {
        val now = 1_000 * hour
        val posts = listOf(post(1, "announcement", now - hour),
            post(2, "event", now - 10 * hour, encodeEvent(ChurchEvent(now + 48 * hour, "Hall", ""))),
            post(3, "event", now - 9 * hour, encodeEvent(ChurchEvent(now + 24 * hour, "Church", ""))),
            post(4, "event", now - 8 * hour, encodeEvent(ChurchEvent(now - 30 * hour, "Past", ""))))
        assertEquals(3L, churchHighlight(posts, now)?.id)
    }

    @Test fun withoutEventsTheNewestAnnouncementShows() {
        val posts = listOf(post(1, "announcement", 10), post(2, "announcement", 20), post(3, "prayer", 30))
        assertEquals(2L, churchHighlight(posts, 0)?.id)
        assertNull(churchHighlight(listOf(post(5, "prayer", 1)), 0))
    }

    @Test fun eventsAndPostCacheRoundTrip() {
        val e = ChurchEvent(123L, "St. Mark’s hall", "Bring a dish")
        assertEquals(e, decodeEvent(encodeEvent(e)))
        assertNull(decodeEvent("not json"))
        val posts = listOf(post(1, "event", 5, encodeEvent(e)))
        assertEquals(posts, decodePosts(encodePosts(posts)))
    }

    @Test fun newEventsDefaultToNextSundayMorning() {
        val wednesday = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 16, 21, 30) }
        val sunday = Calendar.getInstance().apply { timeInMillis = nextSunday10am(wednesday) }
        assertEquals(Calendar.SUNDAY, sunday.get(Calendar.DAY_OF_WEEK))
        assertEquals(20, sunday.get(Calendar.DAY_OF_MONTH))
        assertEquals(10, sunday.get(Calendar.HOUR_OF_DAY))
    }
}
