package org.bibleai

import android.content.SharedPreferences
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Memory verses with a Leitner schedule: a verse you recall moves up a box and comes back
 * after 1, 2, 4, 8, then 16 days; a verse you miss returns to box 1 and comes back tomorrow.
 */
data class MemoryCard(val edition: String, val ref: String, val box: Int = 1, val due: Long, val reviews: Int = 0)

const val MEMORY = "memory-v1"
private val intervals = listOf(1L, 2L, 4L, 8L, 16L)
const val MASTERED_BOX = 5

fun review(card: MemoryCard, knewIt: Boolean, today: Long): MemoryCard {
    val box = if (knewIt) (card.box + 1).coerceAtMost(MASTERED_BOX) else 1
    return card.copy(box = box, due = today + intervals[box - 1], reviews = card.reviews + 1)
}

/** Due cards whose Bible is installed, in review order. */
fun reviewable(due: List<MemoryCard>, installed: Set<String>) = due.filter { it.edition in installed }

/**
 * How many verses Today offers for review: the ones the memory screen will really show, so a verse whose Bible was
 * removed is not counted. While the Bibles are still loading ([installed] empty) every due verse counts.
 */
fun reviewCount(cards: List<MemoryCard>, today: Long, installed: Set<String>): Int =
    dueCards(cards, today).let { due -> if (installed.isEmpty()) due else reviewable(due, installed) }.size

fun dueCards(cards: List<MemoryCard>, today: Long) = cards.filter { it.due <= today }.sortedWith(compareBy({ it.due }, { it.box }))

/** "For God so loved" → "F___ G__ s_ l____": a hint that keeps the shape of every word. */
fun firstLetters(text: String): String = Regex("[\\p{L}\\p{M}\\p{N}]+").replace(text) { m ->
    val w = m.value
    val first = w.codePointAt(0)
    var end = Character.charCount(first)
    // Keep combining marks attached to the first letter so Indic syllables stay legible.
    while (end < w.length && Character.getType(w[end]).let { it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() }) end++
    w.substring(0, end) + "_".repeat((w.length - end).coerceAtMost(8))
}

fun encodeCards(cards: List<MemoryCard>) = JSONArray().apply {
    cards.forEach { put(JSONObject().put("e", it.edition).put("r", it.ref).put("b", it.box).put("d", it.due).put("n", it.reviews)) }
}.toString()

/**
 * The saved verses. Today reads them at every launch, so a damaged list (a hand-edited backup) must not close the app:
 * an unreadable list reads as empty and an unreadable verse is left out.
 */
fun decodeCards(json: String?): List<MemoryCard> {
    if (json.isNullOrBlank()) return emptyList()
    val a = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
    return (0 until a.length()).mapNotNull { i ->
        runCatching { a.getJSONObject(i).let { o -> MemoryCard(o.getString("e"), o.getString("r"), o.getInt("b").coerceIn(1, MASTERED_BOX), o.getLong("d"), o.optInt("n")) } }.getOrNull()
    }
}

fun addMemoryCard(prefs: SharedPreferences, edition: String, ref: String) {
    val cards = decodeCards(prefs.getString(MEMORY, null))
    if (cards.any { it.edition == edition && it.ref == ref }) return
    prefs.edit().putString(MEMORY, encodeCards(cards + MemoryCard(edition, ref, 1, LocalDate.now().toEpochDay()))).apply()
}

/** Every verse whose Bible is installed, in the order they were added: one practice round, as before a recital. */
fun practiceCards(cards: List<MemoryCard>, installed: Set<String>) = cards.filter { it.edition in installed }

/** How a verse is named in a practice round: the same reference may be learned in two Bibles. */
fun practiceKey(card: MemoryCard) = card.edition + "|" + card.ref

/**
 * The verses of a practice round: every installed verse, or only those named in [only] (the ones missed last round),
 * in the order they were added. A verse removed meanwhile drops out without moving the others.
 */
fun practiceRound(cards: List<MemoryCard>, installed: Set<String>, only: List<String>): List<MemoryCard> =
    practiceCards(cards, installed).let { all -> if (only.isEmpty()) all else all.filter { practiceKey(it) in only } }

/** The button after a round with mistakes: a whole phrase for one verse and for several. */
fun practiseMissedLabel(missed: Int): String =
    if (missed == 1) t("Practise the verse I missed") else t("Practise the {0} verses I missed", missed)

/** How each verse went the last time it was practised (true: knew it), by [practiceKey]. Kept on this phone. */
const val PRACTICE_RESULTS = "memory-practice-v1"

fun decodePracticeResults(json: String?): Map<String, Boolean> =
    runCatching { JSONObject(json ?: "").let { o -> o.keys().asSequence().associateWith { o.optBoolean(it) } } }.getOrDefault(emptyMap())

fun encodePracticeResults(results: Map<String, Boolean>): String = JSONObject().apply { results.forEach { (k, v) -> put(k, v) } }.toString()

/** [results] with this round's answer for [key], keeping only verses still in [cards] so removed verses do not pile up. */
fun withPracticeResult(results: Map<String, Boolean>, key: String, knew: Boolean, cards: List<MemoryCard>): Map<String, Boolean> {
    val kept = cards.map(::practiceKey).toSet()
    return (results + (key to knew)).filterKeys { it in kept }
}

/** The verses missed the last time they were practised, as practice keys in the order the verses were added. */
fun missedLastTime(cards: List<MemoryCard>, installed: Set<String>, results: Map<String, Boolean>): List<String> =
    practiceCards(cards, installed).map(::practiceKey).filter { results[it] == false }

fun practiseMissedLastTimeLabel(missed: Int): String =
    if (missed == 1) t("Practise the verse I missed last time") else t("Practise the {0} verses I missed last time", missed)

/** Shown on a verse in "Your verses" after it has been practised. */
fun lastPracticeLabel(knew: Boolean?): String? = when (knew) {
    true -> t("Last practice: knew it")
    false -> t("Last practice: missed")
    null -> null
}

/** "Practice · verse 2 of 5" while practising. */
fun practiceProgress(index: Int, total: Int): String = t("Practice · verse {0} of {1}", index + 1, total)

/** How the practice round went. Practice never changes the review schedule. */
fun practiceResult(known: Int, total: Int): String = when {
    total == 1 && known == 1 -> t("You knew it.")
    total == 1 -> t("Not yet. Practise it once more.")
    known >= total -> t("You knew all {0} verses.", total)
    else -> t("You knew {0} of {1} verses.", known, total)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryVerses(prefs: SharedPreferences, store: ScriptureStore, editions: List<Edition>, dataVersion: Int, show: String = "") {
    val today = LocalDate.now().toEpochDay()
    val offerUndo = LocalUndo.current
    var cards by remember(dataVersion) { mutableStateOf(readKeepingDamaged(prefs, MEMORY, ::decodeCards)) }
    fun save(next: List<MemoryCard>) { cards = next; prefs.edit().putString(MEMORY, encodeCards(next)).apply() }
    val byId = editions.associateBy { it.id }
    // A verse whose Bible is no longer installed must not block the rest of the queue.
    val due = reviewable(dueCards(cards, today), byId.keys)
    var game by rememberSaveable { mutableIntStateOf(when (show) { "fill" -> 1; "order" -> 2; "letters", "letters-type" -> 3; else -> 0 }) } // 0 recall, 1 fill in, 2 word order, 3 first letters
    // Practice: every verse once, without changing the review schedule. -1 when not practising; the size of the round when done.
    // A link (show = "practice-missed") opens a finished round in which the first verse was missed, used by the smoke test.
    val missedLink = show == "practice-missed"
    var practising by rememberSaveable { mutableIntStateOf(when { show == "practice" -> 0; missedLink -> Int.MAX_VALUE; else -> -1 }) }
    var practiceKnown by rememberSaveable { mutableIntStateOf(if (missedLink) (cards.size - 1).coerceAtLeast(0) else 0) }
    // The round's verses (empty: all of them) and the ones missed so far, as practiceKey lines, so a rotation keeps them.
    var roundOnly by rememberSaveable { mutableStateOf("") }
    var roundMissed by rememberSaveable { mutableStateOf(if (missedLink) cards.firstOrNull()?.let(::practiceKey).orEmpty() else "") }
    val practice = practiceRound(cards, byId.keys, roundOnly.lines().filter { it.isNotBlank() })
    fun startPractice(only: String) { roundOnly = only; roundMissed = ""; practising = 0; practiceKnown = 0 }
    var lastPractice by remember(dataVersion) { mutableStateOf(decodePracticeResults(prefs.getString(PRACTICE_RESULTS, null))) }
    fun notePractice(card: MemoryCard, knew: Boolean) {
        lastPractice = withPracticeResult(lastPractice, practiceKey(card), knew, cards)
        prefs.edit().putString(PRACTICE_RESULTS, encodePracticeResults(lastPractice)).apply()
    }

    if (cards.isEmpty()) {
        EmptyState(t("No memory verses yet"), t("In the Bible, tap a verse and choose Learn by heart. Divine Harmony brings it back for review just before you would forget it."))
        return
    }

    if (practising >= 0 && practice.isNotEmpty()) {
        val at = practising.coerceAtMost(practice.size)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
            Text(if (at < practice.size) practiceProgress(at, practice.size) else t("Practice finished"),
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { practising = -1 }) { Text(t("End practice")) }
        }
        val card = practice.getOrNull(at)
        val ed = card?.let { byId[it.edition] }
        if (card != null && ed != null) {
            VerseDrill(card, ed, store, game, { game = it }, show == "letters-type", practice = true, key = "p$at",
                knew = { notePractice(card, true); practiceKnown++; practising = at + 1 },
                missed = { notePractice(card, false); roundMissed = (roundMissed.lines().filter { it.isNotBlank() } + practiceKey(card)).joinToString("\n"); practising = at + 1 })
        } else {
            EmptyState(practiceResult(practiceKnown, practice.size), t("Practice does not change your review schedule."))
            val missed = roundMissed.lines().filter { it.isNotBlank() }.distinct()
            // After mistakes, a shorter round of only the verses missed; otherwise the whole round again.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                if (missed.isNotEmpty()) Button(onClick = { startPractice(missed.joinToString("\n")) }) { Text(practiseMissedLabel(missed.size)) }
                if (missed.isEmpty()) Button(onClick = { startPractice(roundOnly) }) { Text(t("Practise again")) }
                else OutlinedButton(onClick = { startPractice("") }) { Text(t("Practise all verses")) }
                TextButton(onClick = { practising = -1 }) { Text(t("Done")) }
            }
        }
    } else {
        Text(t("{0} to review today · {1} of {2} learned", due.size, cards.count { it.box >= MASTERED_BOX }, cards.size),
            style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 12.dp))
        val card = due.firstOrNull()
        val ed = card?.let { byId[it.edition] }
        if (card != null && ed != null) {
            VerseDrill(card, ed, store, game, { game = it }, show == "letters-type", practice = false, key = "r${card.ref}|${card.reviews}",
                knew = { save(cards.map { if (it == card) review(it, true, today) else it }) },
                missed = { save(cards.map { if (it == card) review(it, false, today) else it }) })
        } else EmptyState(t("All reviewed for today"), t("Come back tomorrow. Verses return just before you are likely to forget them."))
        if (practice.isNotEmpty()) {
            val missedBefore = missedLastTime(cards, byId.keys, lastPractice)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 16.dp)) {
                OutlinedButton(onClick = { startPractice("") }) { Text(t("Practise all verses")) }
                if (missedBefore.isNotEmpty()) OutlinedButton(onClick = { startPractice(missedBefore.joinToString("\n")) }) {
                    Text(practiseMissedLastTimeLabel(missedBefore.size))
                }
            }
            Text(t("Before a recital: say every verse once. Your review schedule stays as it is."), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
    }

    SectionTitle(t("Your verses"))
    cards.sortedWith(compareBy({ it.due }, { it.ref })).forEach { c ->
        val e = byId[c.edition]
        NavRow("${e?.books?.get(c.ref.substringBefore(" "))?.first ?: c.ref.substringBefore(" ")} ${c.ref.substringAfter(" ")}",
            (if (c.box >= MASTERED_BOX) t("Learned") else t("Step {0} of {1}", c.box, MASTERED_BOX)) + " · " +
                (if (c.due <= today) t("due today") else if (c.due - today == 1L) t("next tomorrow") else t("next in {0} days", c.due - today)) +
                (lastPracticeLabel(lastPractice[practiceKey(c)])?.let { "\n" + it } ?: ""),
            titleStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = contentFont(e?.languageTag)),
            trailing = { TextButton(onClick = {
                val index = cards.indexOf(c)
                save(cards - c)
                offerUndo(t("Memory verse removed")) {
                    prefs.edit().putString(MEMORY, encodeCards(restoreAtBy(decodeCards(prefs.getString(MEMORY, null)), c, index) { it.edition + "|" + it.ref })).apply()
                }
            }) { Text(t("Remove")) } }) {}
    }
}

/**
 * One verse to say from memory or play a game with. In a review, [knew] and [missed] move it on the schedule; in
 * [practice] they only count towards the round. [key] changes with each verse, so the hint level starts hidden.
 */
@Composable
private fun VerseDrill(card: MemoryCard, ed: Edition, store: ScriptureStore, game: Int, setGame: (Int) -> Unit, typeAtOnce: Boolean,
                       practice: Boolean, key: String, knew: () -> Unit, missed: () -> Unit) {
    var revealed by rememberSaveable(key) { mutableIntStateOf(0) } // 0 hidden, 1 first letters, 2 full text
    val book = card.ref.substringBefore(" "); val chapter = card.ref.substringAfter(" ").substringBefore(":").toIntOrNull() ?: 1
    val verse = scriptureResult(ed.id, card.ref) { store.chapter(ed, book, chapter).filter { overlaps(it.verse, card.ref.substringAfter(":")) } }
    val text = verse?.getOrNull()?.joinToString(" ") { it.text }.orEmpty()
    val heading = "${ed.books[book]?.first} ${card.ref.substringAfter(" ")}"
    // Four ways to practise: chips that scroll, so long Hindi and Marathi labels are never cut off.
    // Choosing First letters opens the keyboard at once; opening the screen on it does not.
    var chosen by remember { mutableStateOf(typeAtOnce) }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(t("Recall"), t("Fill in"), t("Word order"), t("First letters")).forEachIndexed { i, label ->
            FilterChip(selected = game == i, onClick = { setGame(i); chosen = true }, label = { Text(label) })
        }
    }
    // A game finished without a mistake counts as "I knew it"; after mistakes the reader decides.
    val decide: @Composable (Int) -> Unit = { mistakes ->
        if (gameCountsAsKnown(mistakes)) Column(Modifier.padding(top = 10.dp)) {
            if (!practice) Text(t("Counted as known for your review schedule."), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = knew, modifier = Modifier.padding(top = 8.dp)) { Text(t("Next verse")) }
        } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
            Button(onClick = knew) { Text(t("I knew it")) }
            TextButton(onClick = missed) { Text(t("Not yet")) }
        }
    }
    val seed = card.ref.hashCode() * 31 + card.reviews
    when {
        game == 1 && text.isNotBlank() -> ClozeGame(text, ed.languageTag, seed, { MemoryHero(heading, it, ed.languageTag, true) }, decide)
        game == 2 && text.isNotBlank() -> WordOrderGame(text, ed.languageTag, seed, { MemoryHero(heading, it, ed.languageTag, true) }, decide)
        game == 3 && text.isNotBlank() -> FirstLetterGame(text, ed.languageTag, chosen, { MemoryHero(heading, it, ed.languageTag, true) }, decide)
        else -> {
            MemoryHero(heading, when (revealed) { 0 -> t("Say the verse from memory."); 1 -> firstLetters(text); else -> text }, ed.languageTag, revealed > 0)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 14.dp)) {
                if (revealed < 2) OutlinedButton(onClick = { revealed++ }) { Text(if (revealed == 0) t("Give me a hint") else t("Show the verse")) }
                Button(onClick = knew) { Text(t("I knew it")) }
                if (revealed > 0) TextButton(onClick = missed) { Text(t("Not yet")) }
            }
        }
    }
}

/** The verse card: reference in lamp brass, then the prompt or the verse. */
@Composable
private fun MemoryHero(heading: String, body: String, languageTag: String, scripture: Boolean) {
    Surface(color = LocalHarmony.current.hero, contentColor = LocalHarmony.current.onHero, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.height(IntrinsicSize.Min).padding(22.dp)) {
            LampBar(width = 4.dp)
            Column(Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(heading, style = MaterialTheme.typography.headlineSmall, fontFamily = contentFont(languageTag), color = LocalHarmony.current.lamp)
                Text(body, style = if (scripture) readingStyle(languageTag, 20) else MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
