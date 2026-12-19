package org.bibleai

import java.time.LocalDate

/** The 66-book Protestant canon in order, with chapter counts (USFM codes, as used by every bundled Bible). */
val protestantCanon: List<Pair<String, Int>> = listOf(
    "GEN" to 50, "EXO" to 40, "LEV" to 27, "NUM" to 36, "DEU" to 34, "JOS" to 24, "JDG" to 21, "RUT" to 4,
    "1SA" to 31, "2SA" to 24, "1KI" to 22, "2KI" to 25, "1CH" to 29, "2CH" to 36, "EZR" to 10, "NEH" to 13,
    "EST" to 10, "JOB" to 42, "PSA" to 150, "PRO" to 31, "ECC" to 12, "SNG" to 8, "ISA" to 66, "JER" to 52,
    "LAM" to 5, "EZK" to 48, "DAN" to 12, "HOS" to 14, "JOL" to 3, "AMO" to 9, "OBA" to 1, "JON" to 4,
    "MIC" to 7, "NAM" to 3, "HAB" to 3, "ZEP" to 3, "HAG" to 2, "ZEC" to 14, "MAL" to 4,
    "MAT" to 28, "MRK" to 16, "LUK" to 24, "JHN" to 21, "ACT" to 28, "ROM" to 16, "1CO" to 16, "2CO" to 13,
    "GAL" to 6, "EPH" to 6, "PHP" to 4, "COL" to 4, "1TH" to 5, "2TH" to 3, "1TI" to 6, "2TI" to 4, "TIT" to 3,
    "PHM" to 1, "HEB" to 13, "JAS" to 5, "1PE" to 5, "2PE" to 3, "1JN" to 5, "2JN" to 1, "3JN" to 1, "JUD" to 1, "REV" to 22,
)
val newTestamentStart = protestantCanon.indexOfFirst { it.first == "MAT" }

fun chaptersOf(books: List<Pair<String, Int>>) = books.flatMap { (code, n) -> (1..n).map { "$code $it" } }

/** Splits chapters into [days] groups as evenly as possible, keeping order. */
fun spread(chapters: List<String>, days: Int): List<List<String>> {
    require(days in 1..chapters.size)
    return (0 until days).map { d -> chapters.subList(chapters.size * d / days, chapters.size * (d + 1) / days) }
}

/** Verses for the daily card: well-known, encouraging, and present in every bundled Bible. */
val dailyVerses = listOf(
    "PSA 23:1", "PHP 4:13", "LUK 1:37", "PSA 23:4", "JHN 3:16", "MAT 5:9", "GEN 1:1",
    "ISA 41:10", "JER 29:11", "PRO 3:5", "PRO 3:6", "ROM 8:28", "MAT 11:28", "JOS 1:9", "PSA 46:1",
    "PHP 4:6", "PHP 4:7", "1PE 5:7", "PSA 119:105", "ISA 40:31", "MAT 6:33", "JHN 14:6", "JHN 14:27",
    "ROM 12:2", "2CO 5:17", "GAL 2:20", "EPH 2:8", "EPH 2:10", "HEB 11:1", "HEB 13:5", "JAS 1:5",
    "1JN 1:9", "1JN 4:19", "PSA 27:1", "PSA 34:8", "PSA 37:4", "PSA 91:1", "PSA 121:1", "PSA 121:2",
    "PSA 139:14", "LAM 3:22", "LAM 3:23", "MIC 6:8", "ZEP 3:17", "MAT 5:14", "MAT 7:7", "MAT 28:20",
    "MRK 10:27", "LUK 6:31", "JHN 1:5", "JHN 8:12", "JHN 10:10", "JHN 15:5", "JHN 16:33", "ACT 1:8",
    "ROM 5:8", "ROM 15:13", "1CO 13:4", "1CO 16:14", "2CO 12:9", "COL 3:23", "1TH 5:16", "1TH 5:17",
    "1TH 5:18", "2TI 1:7", "REV 21:4",
)

/** Consecutive days, ending today or yesterday, on which the reader opened a chapter. */
fun readingStreak(days: Set<String>, today: LocalDate): Int {
    var day = if (today.toString() in days) today else today.minusDays(1)
    var streak = 0
    while (day.toString() in days) { streak++; day = day.minusDays(1) }
    return streak
}

/**
 * What Today says about the reading streak, or null when there is none. A streak that ran until yesterday is still
 * alive today, so the message asks for today's reading instead of claiming it was done.
 */
fun streakMessage(days: Set<String>, today: LocalDate): String? {
    val streak = readingStreak(days, today)
    val readToday = today.toString() in days
    return when {
        streak == 0 -> null
        readToday && streak == 1 -> t("You read today. Come back tomorrow to start a streak.")
        readToday -> t("{0} days of reading in a row", streak)
        streak == 1 -> t("You read yesterday. Read today to start a streak.")
        else -> t("{0} days in a row. Read today to keep it going.", streak)
    }
}

/** Keeps the reading log small: only the last 400 days are needed for any streak. */
fun recordReadingDay(days: Set<String>, today: LocalDate): Set<String> =
    (days + today.toString()).filter { runCatching { LocalDate.parse(it) }.getOrNull()?.isAfter(today.minusDays(400)) == true }.toSet()
