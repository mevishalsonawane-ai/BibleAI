package org.bibleai

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class PlanCatchUpTest {
    @After fun english() { Ui.language = "en" }

    private val today = 20_000L

    @Test fun progressWithoutAStartDateIsTakenAsOnSchedule() {
        // Four days read: the next one (index 4) becomes today's reading.
        val start = caughtUpStart(4, today)
        assertEquals(today - 4, start)
        assertEquals(0, planDaysBehind(start, 4, today))
    }

    @Test fun daysNotReadBeforeTodayCountAsBehind() {
        val start = today - 10
        assertEquals(0, planDaysBehind(start, 10, today)) // today's reading is next
        assertEquals(1, planDaysBehind(start, 9, today))  // yesterday's still unread
        assertEquals(6, planDaysBehind(start, 4, today))
        assertEquals(0, planDaysBehind(start, 12, today)) // read ahead
    }

    @Test fun aStartInTheFutureIsNeverBehind() {
        assertEquals(0, planDaysBehind(today + 3, 0, today))
    }

    @Test fun catchingUpIsOfferedFromTwoDaysBehind() {
        assertFalse(offerCatchUp(0)); assertFalse(offerCatchUp(1)); assertTrue(offerCatchUp(2))
    }

    @Test fun catchingUpMakesTheNextUnreadDayTodays() {
        val start = caughtUpStart(4, today)
        assertEquals(0, planDaysBehind(start, 4, today))
        assertEquals(1, planDaysBehind(start, 4, today + 1))
    }

    @Test fun theBehindMessageIsAWholePhraseInEachLanguage() {
        assertEquals("You are 3 days behind this plan.", behindLabel(3))
        assertEquals("You are 1 day behind this plan.", behindLabel(1))
        Ui.language = "hi"
        assertEquals("आप इस योजना में 3 दिन पीछे हैं।", behindLabel(3))
        Ui.language = "mr"
        assertEquals("तुम्ही या योजनेत 3 दिवस मागे आहात.", behindLabel(3))
    }

    @Test fun eachPlanHasItsOwnStart() {
        assertEquals("plan-started-year", planStartKey("year"))
        assertNotEquals(planStartKey("year"), planProgressKey("year"))
    }
}

class MissedLastTimeTest {
    @After fun english() { Ui.language = "en" }

    private val john = MemoryCard("engwebp", "JHN 3:16", due = 0)
    private val psalm = MemoryCard("engwebp", "PSA 23:1", due = 0)
    private val hindi = MemoryCard("hinirv", "PSA 23:1", due = 0)

    @Test fun onlyVersesMissedLastTimeInInstalledBiblesAreOffered() {
        val results = mapOf(practiceKey(john) to false, practiceKey(psalm) to true, practiceKey(hindi) to false)
        assertEquals(listOf(practiceKey(john)), missedLastTime(listOf(john, psalm, hindi), setOf("engwebp"), results))
        assertEquals(listOf(practiceKey(john), practiceKey(hindi)), missedLastTime(listOf(john, psalm, hindi), setOf("engwebp", "hinirv"), results))
    }

    @Test fun aRemovedVerseIsNotOffered() {
        assertEquals(emptyList<String>(), missedLastTime(listOf(psalm), setOf("engwebp"), mapOf(practiceKey(john) to false)))
    }

    @Test fun theRoundIsBuiltFromTheMissedKeys() {
        val cards = listOf(john, psalm)
        val missed = missedLastTime(cards, setOf("engwebp"), mapOf(practiceKey(psalm) to false))
        assertEquals(listOf(psalm), practiceRound(cards, setOf("engwebp"), missed))
    }

    @Test fun theButtonIsAWholePhrase() {
        assertEquals("Practise the verse I missed last time", practiseMissedLastTimeLabel(1))
        assertEquals("Practise the 3 verses I missed last time", practiseMissedLastTimeLabel(3))
        Ui.language = "mr"
        assertEquals("मागच्या वेळी जी 3 वचने आठवली नाहीत त्यांचा सराव करा", practiseMissedLastTimeLabel(3))
    }
}

class PlansMemoryPrayerReviewTest {
    @Test fun aDamagedMemoryListDoesNotCloseTheApp() {
        assertEquals(emptyList<MemoryCard>(), decodeCards("not json"))
        assertEquals(emptyList<MemoryCard>(), decodeCards("{}"))
        val good = MemoryCard("engwebp", "JHN 3:16", 2, 20_000, 3)
        val mixed = "[" + encodeCards(listOf(good)).removeSurrounding("[", "]") + ",{\"e\":\"engwebp\"},42]"
        assertEquals(listOf(good), decodeCards(mixed))
    }

    @Test fun aStepOutsideTheScheduleIsKeptInside() {
        val card = decodeCards("[{\"e\":\"engwebp\",\"r\":\"JHN 3:16\",\"b\":9,\"d\":1}]").single()
        assertEquals(MASTERED_BOX, card.box)
        review(card, true, 2) // would fail for a step past the last interval
    }

    @Test fun aDamagedPrayerListDoesNotCloseTheApp() {
        assertEquals(emptyList<Prayer>(), decodePrayers("[not json"))
        val good = Prayer("1", "Exams", "", "Anita", 1_000)
        val mixed = "[" + encodePrayers(listOf(good)).removeSurrounding("[", "]") + ",{\"id\":\"2\"}]"
        assertEquals(listOf(good), decodePrayers(mixed))
    }

    @Test fun markingAnsweredKeepsWhatWasTyped() {
        val p = Prayer("1", "Exams", "", "", 1_000)
        val edited = withEdits(p, " Anita's exams ", "Anita ", "", " She passed ")
        assertEquals("Anita's exams", edited.title)
        assertEquals("Anita", edited.forWhom)
        assertEquals("She passed", edited.answerNote)
        assertEquals(p.id, edited.id); assertEquals(p.created, edited.created)
    }
}
