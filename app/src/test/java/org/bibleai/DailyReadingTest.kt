package org.bibleai

import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class DailyReadingTest {
    @Test fun dailyReferenceCyclesThroughTheWholeList() {
        val n = dailyVerses.size.toLong()
        for (day in -8L..8L) assertEquals(dailyReference(day), dailyReference(day + n))
        assertEquals(dailyVerses.toSet(), (0 until n).map(::dailyReference).toSet())
        assertEquals(dailyVerses.size, dailyVerses.distinct().size)
    }
    @Test fun passedTimeSchedulesTomorrow() {
        val now = ZonedDateTime.parse("2026-12-02T09:00+05:30[Asia/Kolkata]")
        assertEquals(now.plusDays(1).withHour(8), nextReminder(now, 480))
    }
    @Test fun clockChangeKeepsLocalHour() {
        val now = ZonedDateTime.parse("2026-03-07T12:00-05:00[America/New_York]")
        assertEquals(ZonedDateTime.parse("2026-03-08T08:00-04:00[America/New_York]"), nextReminder(now, 480))
    }
}
